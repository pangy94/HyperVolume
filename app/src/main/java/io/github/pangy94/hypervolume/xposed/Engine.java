package io.github.pangy94.hypervolume.xposed;

import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.TelecomManager;

import io.github.pangy94.hypervolume.Bridge;
import io.github.pangy94.hypervolume.Config;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.libxposed.api.XposedModule;

/**
 * State-machine engine for the confirmed HyperVolume logic.
 *
 * <p>States: IDLE / MUSIC_ONLY / DUCKED / CALL / TTS / SUSPENDED. Every tick recomputes the
 * desired state from the player snapshot; writes are absolute gains with smootherstep easing,
 * so repeated ticks are idempotent and an interrupted fade retargets from the current level.</p>
 */
final class Engine implements Runnable {

    private static final long CONFIG_TTL_MS = 1000L;
    private static final long DIAG_MS = 2000L;
    private static final long STOP_GRACE_MS = 1500L;
    private static final long START_CONFIRM_MS = 400L;
    private static final long PRIMARY_HYSTERESIS_MS = 800L;
    private static final long CALL_GRACE_MS = 500L;
    private static final long TTS_GRACE_MS = 500L;
    private static final long TTS_MAX_MS = 60000L;

    private static volatile Engine sInstance;
    private static volatile Context sContext;
    private static volatile Object sAudioService;

    private enum State { IDLE, MUSIC_ONLY, DUCKED, CALL, TTS, SUSPENDED }

    private final Context context;
    private HandlerThread thread;
    private Handler handler;
    private volatile boolean stopped;

    private final DuckController duck = new DuckController();

    /** package -> uptime when it became audible after a silence gap. */
    private final LinkedHashMap<String, Long> activation = new LinkedHashMap<>();
    /** package -> last time it was audible, used for the 1.5 s stop grace. */
    private final LinkedHashMap<String, Long> audibleAt = new LinkedHashMap<>();
    private final LinkedHashMap<String, Long> focusSeenAt = new LinkedHashMap<>();
    private Set<String> active = new HashSet<>();

    private State state = State.IDLE;
    private long stateAt;
    private String lastReason = "-";
    private String primary = "-";
    private String lastForeground;
    private long lastForegroundAt;
    private String foregroundKey;
    private long foregroundSince;
    private String focusInfo = "-";
    private String playInfo = "-";
    private String duckInfo = "-";
    private String targetInfo = "-";
    private String fgInfo = "-";
    private String volInfo = "-";
    private String rawInfo = "-";
    private String guardInfo = "-";
    private int lastMusicVolume = -1;

    private boolean callActive;
    private long lastCallSeen;
    private boolean ttsActive;
    private long ttsStart;
    private long ttsLastSeen;
    private long ttsIgnoreUntil;
    private String ttsPkg = "-";

    private final java.util.ArrayDeque<String> history = new java.util.ArrayDeque<>();
    private long historyAt;
    private String historyKey = "";

    private Config cfg;
    private long cfgAt;
    private long diagAt;
    private AudioManager am;
    private String lastError = "";

    private Engine(Context context) {
        this.context = context;
        if (sAudioService != null) {
            duck.setAudioService(sAudioService);
        }
        loadHistory();
    }

    private void loadHistory() {
        try {
            String raw = Settings.System.getString(context.getContentResolver(),
                    Bridge.SETTINGS_LOG);
            if (raw == null || raw.isEmpty()) {
                return;
            }
            for (String line : raw.split("\\n")) {
                if (!line.isEmpty()) {
                    history.addLast(line);
                }
            }
            while (history.size() > 40) {
                history.removeFirst();
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ lifecycle

    static void boot(XposedModule module) {
        if (sInstance != null) {
            return;
        }
        Context ctx = sContext != null ? sContext : systemContext();
        if (ctx == null) {
            return;
        }
        sContext = ctx;
        Engine engine = new Engine(ctx);
        sInstance = engine;
        engine.thread = new HandlerThread("HyperVolume-Engine");
        engine.thread.start();
        engine.handler = new Handler(engine.thread.getLooper());
        engine.handler.post(engine);
    }

    static void shutdown() {
        Engine engine = sInstance;
        sInstance = null;
        if (engine != null) {
            engine.stopped = true;
            try {
                engine.duck.clearAll();
            } catch (Throwable ignored) {
            }
            try {
                if (engine.handler != null) {
                    engine.handler.removeCallbacksAndMessages(null);
                }
                if (engine.thread != null) {
                    engine.thread.quitSafely();
                }
            } catch (Throwable ignored) {
            }
        }
        sContext = null;
        // Keep sAudioService across hot reload so focus detection keeps working.
    }

    static void provideContext(Context context) {
        if (context == null) {
            return;
        }
        sContext = context;
        if (sInstance == null) {
            boot(null);
        }
    }

    private static final java.util.concurrent.atomic.AtomicInteger VOLUME_BLOCKED =
            new java.util.concurrent.atomic.AtomicInteger();

    static void noteVolumeBlocked() {
        VOLUME_BLOCKED.incrementAndGet();
    }

    static void provideAudioService(Object service) {
        if (service == null) {
            return;
        }
        sAudioService = service;
        Engine engine = sInstance;
        if (engine != null) {
            engine.duck.setAudioService(service);
        } else if (sContext != null) {
            boot(null);
        }
    }

    private static Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Object ctx = at.getMethod("getSystemContext").invoke(thread);
                if (ctx instanceof Context) {
                    return (Context) ctx;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------ loop

    @Override
    public void run() {
        if (stopped) {
            return;
        }
        Context ctx = context != null ? context : sContext;
        try {
            if (ctx == null) {
                lastError = "no-context";
            } else {
                step(ctx);
            }
        } catch (Throwable t) {
            StackTraceElement[] frames = t.getStackTrace();
            lastError = "step:" + t.getClass().getSimpleName()
                    + (frames.length > 0 ? "@" + frames[0] : "");
            try {
                if (ctx != null) {
                    writeDiag(ctx);
                }
            } catch (Throwable ignored) {
            }
        }
        long delay = cfg == null ? 800L : Math.max(400L, cfg.pollMs);
        if (duck.busy()) {
            delay = 40L;
        }
        Handler h = handler;
        if (!stopped && h != null) {
            h.postDelayed(this, delay);
        }
    }

    private void step(Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (cfg == null || now - cfgAt > CONFIG_TTL_MS) {
            cfg = loadConfig(ctx);
            cfgAt = now;
        }
        if (am == null) {
            am = ctx.getSystemService(AudioManager.class);
        }
        if (!duck.available()) {
            transition(State.SUSPENDED, now, "players-unavailable");
            restore();
            writeDiagThrottled(ctx, now);
            return;
        }

        Set<String> focusNow = duck.focusPackages(ctx);
        String focusPkg = duck.focusOwner(ctx);
        focusInfo = focusPkg == null ? duck.focusDebug() : focusPkg;

        String fgRaw = duck.foregroundFullscreenPackage(ctx);
        String foreground;
        if (isHomeSurface(fgRaw)) {
            foreground = lastForeground != null && now - lastForegroundAt < 30000
                    ? lastForeground : null;
        } else if (fgRaw != null && !isSystemSurface(fgRaw)) {
            lastForeground = fgRaw;
            lastForegroundAt = now;
            foreground = fgRaw;
        } else {
            foreground = lastForeground != null && now - lastForegroundAt < 30000
                    ? lastForeground : null;
        }

        if (!java.util.Objects.equals(foreground, foregroundKey)) {
            foregroundKey = foreground;
            foregroundSince = now;
        }
        fgInfo = "raw=" + fgRaw + ",fg=" + foreground + ",last=" + lastForeground;
        Set<String> audible = duck.audiblePackages(ctx, foreground, focusNow);
        for (String pkg : focusNow) {
            focusSeenAt.put(pkg, now);
        }
        focusSeenAt.entrySet().removeIf(e -> now - e.getValue() > 3000);
        // Some HyperOS apps (Douyin after a long background) briefly request focus on resume
        // and then play without holding the top focus slot. Use that recent focus request as
        // extra evidence, but only for the current full-screen foreground app.
        if (foreground != null && !audible.contains(foreground)
                && now - foregroundSince >= 500
                && now - focusSeenAt.getOrDefault(foreground, 0L) < 3000
                && duck.startedMediaPackages(ctx).contains(foreground)) {
            audible.add(foreground);
        }
        audible.removeIf(Engine::isSystemSurface);
        rawInfo = duck.debugPlayers(ctx);

        for (String pkg : audible) {
            audibleAt.put(pkg, now);
            if (!activation.containsKey(pkg)) {
                activation.put(pkg, now);
            }
        }
        audibleAt.entrySet().removeIf(e -> now - e.getValue() > STOP_GRACE_MS);
        activation.keySet().removeIf(pkg -> !audibleAt.containsKey(pkg));
        active = new HashSet<>(audible);
        for (String pkg : audibleAt.keySet()) {
            if (!isSystemSurface(pkg)) {
                active.add(pkg);
            }
        }
        playInfo = join(audible);

        boolean callNow = detectCall(ctx);
        if (callNow) {
            lastCallSeen = now;
        }
        boolean call = callNow || (callActive && now - lastCallSeen < CALL_GRACE_MS);
        if (call && !callActive) {
            callActive = true;
            transition(State.CALL, now, "call-start");
        } else if (!call && callActive) {
            callActive = false;
        }

        Set<String> tts = duck.ttsPackages(ctx);
        if (now < ttsIgnoreUntil) {
            tts.clear();
        }
        if (!tts.isEmpty()) {
            ttsActive = true;
            ttsStart = ttsStart == 0 ? now : ttsStart;
            ttsLastSeen = now;
            ttsPkg = tts.iterator().next();
        } else if (ttsActive && now - ttsLastSeen > TTS_GRACE_MS) {
            ttsActive = false;
            ttsStart = 0;
        }
        if (ttsActive && now - ttsStart > TTS_MAX_MS) {
            // Safety release: do not let a continuously repeating announcement duck music forever.
            ttsActive = false;
            ttsStart = 0;
            ttsIgnoreUntil = now + 30000L;
            transition(State.MUSIC_ONLY, now, "tts-timeout");
        }

        if (!cfg.enabled || !cfg.duck.enabled) {
            transition(State.IDLE, now, cfg.enabled ? "duck-off" : "disabled");
            restore();
            primary = "-";
            duckInfo = "-";
        } else if (callActive) {
            transition(State.CALL, now, "call");
            duck.applyToAll(ctx, 0f, 300);
            primary = "-";
            duckInfo = "call";
            targetInfo = "all-media:0";
        } else if ((ttsActive && "com.tencent.mm".equals(ttsPkg))
                || wechatVoice(ctx, focusNow, foreground)) {
            String voicePkg = "com.tencent.mm";
            transition(State.TTS, now, "tts:" + voicePkg);
            Set<String> targets = duck.startedMediaPackages(ctx);
            targets.remove(voicePkg);
            float level = cfg.duck.zeroVoice ? 0f : cfg.duck.factor / 100f;
            duck.applyLevel(ctx, new ArrayList<>(targets), level, cfg.duck.rampMs);
            primary = voicePkg;
            duckInfo = cfg.duck.zeroVoice ? "zero-voice" : "tts";
            targetInfo = join(targets);
        } else {
            stateAt = state == State.CALL || state == State.TTS ? now : stateAt;
            if (active.size() >= 2) {
                String chosen = choosePrimary(now, focusPkg, foreground);
                primary = chosen == null ? "-" : chosen;
                List<String> targets = new ArrayList<>();
                for (String pkg : active) {
                    if (!pkg.equals(primary)
                            && (cfg.onlyApps.isEmpty() || cfg.onlyApps.contains(pkg))) {
                        targets.add(pkg);
                    }
                }
                if (state != State.DUCKED) {
                    transition(State.DUCKED, now, "primary:" + primary);
                } else if (!primary.equals(lastReason.replace("primary:", ""))) {
                    lastReason = "primary:" + primary;
                }
                duck.apply(ctx, targets, cfg.duck.factor, cfg.duck.rampMs);
                targetInfo = join(targets);
                duckInfo = targets.isEmpty() ? "idle" : "on:" + targets.size() + ":" + cfg.duck.factor;
            } else {
                transition(active.size() == 1 ? State.MUSIC_ONLY : State.IDLE, now,
                        active.isEmpty() ? "silent" : "single:" + active.iterator().next());
                restore();
                primary = active.isEmpty() ? "-" : active.iterator().next();
                duckInfo = "-";
                targetInfo = "-";
            }
        }

        guardVolume(ctx, now, foreground);
        recordHistory(ctx, now);
        writeDiagThrottled(ctx, now);
    }

    private void transition(State next, long now, String reason) {
        if (state != next) {
            state = next;
            stateAt = now;
            lastReason = reason;
        } else if (!reason.equals(lastReason) && !"call".equals(reason)) {
            lastReason = reason;
        }
    }

    private String choosePrimary(long now, String focusPkg, String foreground) {
        if (active.isEmpty()) {
            return null;
        }
        String newest = null;
        long best = Long.MIN_VALUE;
        for (String pkg : active) {
            long at = activation.getOrDefault(pkg, 0L);
            if (at > best || (at == best && (newest == null || pkg.compareTo(newest) < 0))) {
                best = at;
                newest = pkg;
            }
        }
        String preferred = newest;
        // A full-screen foreground app is the user's explicit context: it wins even when its
        // audio started earlier. PiP/split apps never reach here as foreground.
        if (foreground != null && active.contains(foreground)) {
            preferred = foreground;
        } else if (focusPkg != null && active.contains(focusPkg)) {
            preferred = focusPkg;
        }
        return preferred;
    }

    private void restore() {
        duck.applyLevel(context, new ArrayList<>(), 1f, cfg == null ? 1500 : cfg.duck.rampMs);
    }

    /** Optional WeChat voice-message / announcement shortcut: only when it holds focus. */
    private boolean wechatVoice(Context ctx, Set<String> focusNow, String foreground) {
        if (cfg == null || !cfg.duck.zeroVoice) {
            return false;
        }
        if (!"com.tencent.mm".equals(foreground) || !focusNow.contains("com.tencent.mm")) {
            return false;
        }
        return duck.startedMediaPackages(ctx).contains("com.tencent.mm");
    }

    private boolean detectCall(Context ctx) {
        try {
            if (am != null) {
                int mode = am.getMode();
                if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            TelecomManager tm = ctx.getSystemService(TelecomManager.class);
            return tm != null && tm.isInCall();
        } catch (Throwable t) {
            return false;
        }
    }

    private void recordHistory(Context ctx, long now) {
        String key = state + "|" + lastReason + "|" + playInfo + "|" + primary
                + "|" + targetInfo + "|" + focusInfo + "|" + volInfo;
        if (key.equals(historyKey) && now - historyAt < 3000L) {
            return;
        }
        historyKey = key;
        historyAt = now;
        String time = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",
                Locale.ROOT).format(new java.util.Date());
        history.addLast(time + " state=" + state + " why=" + lastReason
                + " play=" + playInfo + " pri=" + primary
                + " tgt=" + targetInfo + " focus=" + focusInfo
                + " vol=" + volInfo + " fg=" + fgInfo);
        while (history.size() > 40) {
            history.removeFirst();
        }
        StringBuilder sb = new StringBuilder();
        for (String line : history) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line);
        }
        try {
            Settings.System.putString(ctx.getContentResolver(), Bridge.SETTINGS_LOG,
                    sb.toString());
        } catch (Throwable ignored) {
        }
    }

    private void guardVolume(Context ctx, long now, String foreground) {
        try {
            int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            boolean douyin = "com.ss.android.ugc.aweme".equals(foreground);
            if (cfg != null && cfg.enabled && douyin
                    && lastMusicVolume > max / 2 && cur == max / 2) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, lastMusicVolume, 0);
                guardInfo = "restore:" + lastMusicVolume;
                cur = lastMusicVolume;
            } else if (guardInfo.startsWith("restore:") && cur == lastMusicVolume) {
                guardInfo = "-";
            }
            lastMusicVolume = cur;
            volInfo = cur + "/" + max;
        } catch (Throwable ignored) {
        }
    }

    private void writeDiagThrottled(Context ctx, long now) {
        if (now - diagAt < DIAG_MS) {
            return;
        }
        diagAt = now;
        writeDiag(ctx);
    }

    private Config loadConfig(Context ctx) {
        try (android.database.Cursor cursor = ctx.getContentResolver()
                .query(Bridge.CONFIG_URI, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String json = cursor.getString(0);
                if (json != null && !json.isEmpty()) {
                    return Config.parse(json);
                }
            }
        } catch (Throwable t) {
            lastError = "cfg:" + t.getClass().getSimpleName();
        }
        return Config.defaults();
    }

    private void writeDiag(Context ctx) {
        String value = "v" + Bridge.VERSION_NAME
                + ";pkg=" + Bridge.PKG
                + ";enabled=" + (cfg != null && cfg.enabled)
                + ";state=" + state
                + ";why=" + lastReason
                + ";duck=" + duckInfo
                + ";tgt=" + targetInfo
                + ";fg=" + fgInfo
                + ";play=" + playInfo
                + ";pri=" + primary
                + ";vol=" + volInfo
                + ";focus=" + focusInfo
                + ";vb=" + VOLUME_BLOCKED.get()
                + ";g=" + guardInfo
                + ";raw=" + rawInfo
                + ";dErr=" + duck.lastError()
                + ";err=" + lastError
                + ";ts=" + System.currentTimeMillis();
        try {
            Settings.System.putString(ctx.getContentResolver(), Bridge.SETTINGS_DIAG, value);
        } catch (Throwable t) {
            lastError = "diag:" + t.getClass().getSimpleName();
        }
    }

    private static String join(java.util.Collection<String> packages) {
        if (packages == null || packages.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (String pkg : packages) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(pkg);
        }
        return sb.toString();
    }

    private static boolean isHomeSurface(String pkg) {
        if (pkg == null) {
            return false;
        }
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.equals("com.miui.home") || p.contains("launcher");
    }

    private static boolean isSystemSurface(String pkg) {
        if (pkg == null) {
            return true;
        }
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.equals("android")
                || p.equals("com.android.systemui")
                || p.equals("com.miui.home")
                || p.equals("io.github.pangy94.hypervolume")
                || p.equals("com.android.settings")
                || p.equals("com.miui.securitycenter")
                || p.equals("com.android.incallui")
                || p.contains("launcher")
                || p.contains("dialer")
                || p.contains("permissioncontroller");
    }
}
