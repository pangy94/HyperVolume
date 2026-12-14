package io.github.pangy94.hypervolume.xposed;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.util.Log;

import io.github.pangy94.hypervolume.DuckPolicy;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Per-app ducking of background players.
 *
 * <p>Android keeps one volume per stream, so a background music app cannot be turned down with
 * {@code setStreamVolume} without also turning down the foreground app. The framework tracks
 * every player in {@code PlaybackActivityMonitor} and exposes a per-player {@code PlayerProxy};
 * setting its volume multiplies only that player's output. That is the same primitive the
 * framework uses for audio-focus ducking, but here it is driven by our own foreground/background
 * rule with a user-chosen factor.</p>
 *
 * <p>Volume changes are applied as VolumeShaper fades on the player itself; the system stream
 * like a cross-fade. The engine polls faster while {@link #busy()} is true, which turns a 1.5 s
 * fade into roughly a dozen small steps without blocking the engine thread.</p>
 *
 * <p>Two discovery paths are supported: the internal player registry of AudioService, and the
 * public-ish {@code AudioManager#getActivePlaybackConfigurations()} listed for the system uid.
 * The second one keeps ducking (and restoration) working when the internal field lookup fails.</p>
 *
 * <p>All access is reflection and is guarded: failures only surface in the diagnostics.</p>
 */
final class DuckController {

    private static final String TAG = "HyperVolume";


    private Object audioService;
    private Object monitor;
    private Object playerLock;
    private Field playersField;

    private Method getPlayerProxy;
    private Method getClientUid;
    private Method getPlayerState;
    private Method getPlayerInterfaceId;
    private Method getAudioAttributes;
    private Method isMuted;
    private Method setVolume;
    private Method getVolume;
    private Method amGetConfigs;

    private Object audioManager;
    private boolean apcReady;
    private boolean unavailable;

    /** piid -> the player we are fading, plus its current volume, so it can be restored. */
    private final Map<Integer, Slot> applied = new LinkedHashMap<>();
    private boolean fading;

    private String lastError = "";
    private boolean sawService;

    static final class Slot {
        final Object apc;
        float level;
        float from;
        float target;
        long rampStart;
        long rampMs;
        long lastDesiredAt;
        int failures;

        Slot(Object apc, float level) {
            this.apc = apc;
            this.level = level;
            this.from = level;
            this.target = level;
        }
    }

    void setAudioService(Object service) {
        if (service != null) {
            this.audioService = service;
            this.sawService = true;
        }
    }

    String lastError() {
        return lastError;
    }

    /** True while a fade is still running; the engine shortens its poll interval meanwhile. */
    boolean busy() {
        return fading;
    }

    // ------------------------------------------------------------------ discovery

    private boolean ensureApc() {
        if (apcReady) {
            return true;
        }
        try {
            Class<?> apc = Class.forName("android.media.AudioPlaybackConfiguration");
            getClientUid = apc.getMethod("getClientUid");
            getPlayerState = apc.getMethod("getPlayerState");
            getPlayerProxy = apc.getMethod("getPlayerProxy");
            getAudioAttributes = apc.getMethod("getAudioAttributes");
            try {
                isMuted = apc.getMethod("isMuted");
            } catch (Throwable ignored) {
                isMuted = null; // older framework without the muted-state API
            }
            try {
                getPlayerInterfaceId = apc.getMethod("getPlayerInterfaceId");
            } catch (Throwable ignored) {
                getPlayerInterfaceId = null;
            }
            Class<?> proxy = Class.forName("android.media.PlayerProxy");
            setVolume = proxy.getMethod("setVolume", float.class);
            try {
                getVolume = proxy.getMethod("getVolume");
            } catch (Throwable ignored) {
                getVolume = null;
            }
            apcReady = true;
            return true;
        } catch (Throwable t) {
            lastError = "apc:" + t.getClass().getSimpleName();
            return false;
        }
    }

    private boolean resolveService() {
        if (unavailable || audioService == null || !ensureApc()) {
            return false;
        }
        if (playersField != null) {
            return true;
        }
        try {
            monitor = null;
            for (String name : new String[]{"mPlaybackMonitor", "mPlaybackActivityMonitor"}) {
                try {
                    Field f = findField(audioService.getClass(), name);
                    f.setAccessible(true);
                    Object value = f.get(audioService);
                    if (value != null) {
                        monitor = value;
                        break;
                    }
                } catch (NoSuchFieldException ignored) {
                    // try the next candidate name
                }
            }
            if (monitor == null) {
                lastError = "no-playback-monitor";
                return false;
            }
            Field lockField = findField(monitor.getClass(), "mPlayerLock");
            lockField.setAccessible(true);
            playerLock = lockField.get(monitor);
            Field field = findField(monitor.getClass(), "mPlayers");
            field.setAccessible(true);
            playersField = field;
            return true;
        } catch (Throwable t) {
            lastError = "resolve:" + t.getClass().getSimpleName();
            unavailable = true;
            return false;
        }
    }

    /** Players from our internal registry, or the AudioManager configuration list as fallback. */
    private List<Object> snapshot(Context ctx) {
        List<Object> out = new ArrayList<>();
        if (resolveService()) {
            try {
                synchronized (playerLock) {
                    Object map = playersField.get(monitor);
                    if (map instanceof Map) {
                        out.addAll(((Map<?, ?>) map).values());
                        return out;
                    }
                }
            } catch (Throwable t) {
                lastError = "scan:" + t.getClass().getSimpleName();
            }
        }
        return fromAudioManager(ctx);
    }

    private List<Object> fromAudioManager(Context ctx) {
        List<Object> out = new ArrayList<>();
        try {
            if (audioManager == null) {
                audioManager = ctx.getSystemService(AudioManager.class);
                amGetConfigs = AudioManager.class.getMethod("getActivePlaybackConfigurations");
            }
            Object value = amGetConfigs.invoke(audioManager);
            if (value instanceof List) {
                out.addAll((List<?>) value);
            }
        } catch (Throwable t) {
            lastError = "am:" + t.getClass().getSimpleName();
        }
        return out;
    }

    private java.util.List<?> focusStack() {
        Object service = resolveAudioService();
        if (service == null) {
            return null;
        }
        Object mfc = readField(service, "mMediaFocusControl");
        Object stack = readField(mfc != null ? mfc : service, "mFocusStack");
        return stack instanceof java.util.List ? (java.util.List<?>) stack : null;
    }

    private String entryPackage(Context ctx, Object entry) {
        if (entry == null) {
            return null;
        }
        String pkg = readString(entry, "mPackageName", "mPackage", "mPack");
        if (pkg != null && !pkg.isEmpty()) {
            return pkg;
        }
        String clientId = readString(entry, "mClientId", "mClient");
        if (clientId == null) {
            return null;
        }
        try {
            String best = null;
            for (android.content.pm.ApplicationInfo ai : ctx.getPackageManager()
                    .getInstalledApplications(0)) {
                if (clientId.contains(ai.packageName)
                        && (best == null || ai.packageName.length() > best.length())) {
                    best = ai.packageName;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Package currently holding audio focus, from AudioService's focus stack. */
    String focusOwner(Context ctx) {
        java.util.List<?> list = focusStack();
        if (list == null || list.isEmpty()) {
            return null;
        }
        return entryPackage(ctx, list.get(list.size() - 1));
    }

    /** All packages currently present in the audio focus stack. */
    java.util.Set<String> focusPackages(Context ctx) {
        java.util.HashSet<String> out = new java.util.HashSet<>();
        java.util.List<?> list = focusStack();
        if (list == null) {
            return out;
        }
        for (Object entry : list) {
            String pkg = entryPackage(ctx, entry);
            if (pkg != null) {
                out.add(pkg);
            }
        }
        return out;
    }

    /** Whether the package requested audio focus at all (playing apps normally do). */
    boolean hasFocus(Context ctx, String pkg) {
        java.util.List<?> list = focusStack();
        if (list == null || pkg == null) {
            return false;
        }
        for (Object entry : list) {
            if (pkg.equals(entryPackage(ctx, entry))) {
                return true;
            }
        }
        return false;
    }

    boolean available() {
        return ensureApc();
    }

    /** Top full-screen activity package; PiP/split windows are not treated as foreground. */
    String foregroundFullscreenPackage(Context ctx) {
        try {
            Class<?> atm = Class.forName("android.app.ActivityTaskManager");
            Object service = atm.getMethod("getService").invoke(null);
            if (service != null) {
                Object top = service.getClass().getMethod("getTopActivity").invoke(service);
                if (top instanceof android.content.ComponentName) {
                    return ((android.content.ComponentName) top).getPackageName();
                }
            }
        } catch (Throwable ignored) {
        }
        return foregroundPackage(ctx);
    }

    /** Short diagnostic for why focusOwner() returned nothing. */
    String focusDebug() {
        Object service = resolveAudioService();
        if (service == null) {
            return "noSvc:" + resolveError + ":" + binderInfo;
        }
        Object mfc = readField(service, "mMediaFocusControl");
        if (mfc == null) {
            return "noMfc:" + service.getClass().getSimpleName();
        }
        Object stack = readField(mfc, "mFocusStack");
        if (stack == null) {
            return "noStack:" + mfc.getClass().getSimpleName();
        }
        if (stack instanceof java.util.List) {
            return "list:" + ((java.util.List<?>) stack).size();
        }
        return "type:" + stack.getClass().getSimpleName();
    }

    /** Find AudioService even after a hot reload cleared the captured instance. */
    private String resolveError = "";
    private String binderInfo = "";

    private Object resolveAudioService() {
        Object svc = audioService;
        if (svc != null) {
            return svc;
        }
        try {
            Object binder = null;
            try {
                Class<?> sm = Class.forName("android.os.ServiceManager");
                binder = sm.getMethod("getService", String.class).invoke(null, "audio");
            } catch (Throwable ignored) {
            }
            binderInfo = binder == null ? "null" : binder.getClass().getName();
            if (binder == null) {
                try {
                    Class<?> am = Class.forName("android.media.AudioManager");
                    java.lang.reflect.Field f = am.getDeclaredField("sService");
                    f.setAccessible(true);
                    binder = f.get(null);
                    binderInfo = binder == null ? "null2" : binder.getClass().getName();
                } catch (Throwable ignored) {
                }
            }
            if (binder != null) {
                if (binder.getClass().getName().contains("AudioService")) {
                    audioService = binder;
                    return binder;
                }
                try {
                    Object local = binder.getClass()
                            .getMethod("queryLocalInterface", String.class)
                            .invoke(binder, "android.media.IAudioService");
                    if (local != null) {
                        Object outer = readField(local, "this");
                        if (outer != null
                                && outer.getClass().getName().contains("AudioService")) {
                            audioService = outer;
                            return outer;
                        }
                    }
                } catch (Throwable ignored) {
                }
                Object outer = readField(binder, "this");
                if (outer != null && outer.getClass().getName().contains("AudioService")) {
                    audioService = outer;
                    return outer;
                }
                for (java.lang.reflect.Field f : binder.getClass().getDeclaredFields()) {
                    if (f.getName().startsWith("this$")) {
                        f.setAccessible(true);
                        Object candidate = f.get(binder);
                        if (candidate != null
                                && candidate.getClass().getName().contains("AudioService")) {
                            audioService = candidate;
                            return candidate;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            resolveError = t.getClass().getSimpleName() + ":" + t.getMessage();
        }
        return null;
    }

    private static Object readField(Object target, String name) {
        try {
            java.lang.reflect.Field f = findField(target.getClass(), name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String readString(Object target, String... names) {
        for (String name : names) {
            Object v = readField(target, name);
            if (v instanceof String) {
                return (String) v;
            }
        }
        return null;
    }

    /** Foreground package from ActivityManager, if it is a normal app. */
    String foregroundPackage(Context ctx) {
        try {
            android.app.ActivityManager am =
                    ctx.getSystemService(android.app.ActivityManager.class);
            if (am == null) {
                return null;
            }
            for (android.app.ActivityManager.RunningAppProcessInfo p
                    : am.getRunningAppProcesses()) {
                if (p.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                        && p.pkgList != null && p.pkgList.length > 0) {
                    return p.pkgList[0];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** True if the package owns a player that is not idle (started or paused). */
    boolean hasMediaPlayer(Context ctx, String pkg) {
        if (pkg == null || !ensureApc()) {
            return false;
        }
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                int uid = (Integer) getClientUid.invoke(apc);
                String[] packages = pm.getPackagesForUid(uid);
                if (packages == null) {
                    continue;
                }
                boolean match = false;
                for (String p : packages) {
                    if (pkg.equals(p)) {
                        match = true;
                        break;
                    }
                }
                if (!match) {
                    continue;
                }
                int state = (Integer) getPlayerState.invoke(apc);
                if (state == 2 && audible(apc)) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** Compact raw state of every player, for exported diagnostics. */
    String debugPlayers(Context ctx) {
        if (!ensureApc()) {
            return "-";
        }
        PackageManager pm = ctx.getPackageManager();
        StringBuilder sb = new StringBuilder();
        for (Object apc : snapshot(ctx)) {
            try {
                int state = (Integer) getPlayerState.invoke(apc);
                int uid = (Integer) getClientUid.invoke(apc);
                String[] packages = pm.getPackagesForUid(uid);
                String name = packages != null && packages.length > 0
                        ? packages[0] : String.valueOf(uid);
                if (sb.length() > 0) {
                    sb.append('|');
                }
                sb.append(name).append(':').append(state)
                        .append(isMutedPlayer(apc) ? "m" : "")
                        .append("@").append(String.format(java.util.Locale.ROOT, "%.2f", playerVolume(apc)));
            } catch (Throwable ignored) {
                // skip this player only
            }
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }

    // ------------------------------------------------------------------ public API

    private int usageOf(Object apc) {
        try {
            AudioAttributes attr = (AudioAttributes) getAudioAttributes.invoke(apc);
            return attr == null ? -1 : attr.getUsage();
        } catch (Throwable t) {
            return -1;
        }
    }

    private void addPackages(PackageManager pm, int uid, Set<String> out) {
        String[] packages = pm.getPackagesForUid(uid);
        if (packages != null) {
            for (String pkg : packages) {
                if (pkg != null) {
                    out.add(pkg);
                }
            }
        }
    }

    /**
     * Audible media packages using the confirmed confidence levels:
     * A = started, unmuted, known gain > 0.02; B = no gain info but focus/foreground evidence;
     * C (started, no gain, no focus, not foreground) is ignored so preload players do not count.
     */
    Set<String> audiblePackages(Context ctx, String foreground, Set<String> focus) {
        Set<String> out = new HashSet<>();
        if (!ensureApc()) {
            return out;
        }
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                if (!isStarted(apc) || isMutedPlayer(apc)) {
                    continue;
                }
                if (usageOf(apc) != AudioAttributes.USAGE_MEDIA) {
                    continue;
                }
                int uid = (Integer) getClientUid.invoke(apc);
                String[] packages = pm.getPackagesForUid(uid);
                if (packages == null || packages.length == 0) {
                    continue;
                }
                float vol = playerVolume(apc);
                boolean known = vol >= 0f;
                boolean candidate = known && vol > 0.02f;
                if (!known) {
                    // B level: no gain info, but the package holds audio focus. Foreground
                    // alone is not enough (a muted app can still have a started preload).
                    for (String pkg : packages) {
                        if (focus != null && focus.contains(pkg)) {
                            candidate = true;
                            break;
                        }
                    }
                }
                if (candidate) {
                    for (String pkg : packages) {
                        if (pkg != null) {
                            out.add(pkg);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** Started, unmuted media players of any gain, used for call/TTS silence. */
    Set<String> startedMediaPackages(Context ctx) {
        Set<String> out = new HashSet<>();
        if (!ensureApc()) {
            return out;
        }
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                if (!isStarted(apc) || isMutedPlayer(apc)
                        || usageOf(apc) != AudioAttributes.USAGE_MEDIA) {
                    continue;
                }
                addPackages(pm, (Integer) getClientUid.invoke(apc), out);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** Short voice prompts / navigation announcements currently playing. */
    Set<String> ttsPackages(Context ctx) {
        Set<String> out = new HashSet<>();
        if (!ensureApc()) {
            return out;
        }
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                if (!isStarted(apc) || isMutedPlayer(apc)) {
                    continue;
                }
                int usage = usageOf(apc);
                // Navigation announcements are intentionally NOT treated as TTS: they follow
                // the normal media rules and must not duck music by themselves.
                if (usage != AudioAttributes.USAGE_ASSISTANT
                        && usage != AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY) {
                    continue;
                }
                addPackages(pm, (Integer) getClientUid.invoke(apc), out);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** Packages that currently have at least one started, unmuted player. */
    Set<String> playingPackages(Context ctx) {
        Set<String> out = new HashSet<>();
        if (!ensureApc()) {
            return out;
        }
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                if (!isStarted(apc) || !audible(apc)) {
                    continue;
                }
                int uid = (Integer) getClientUid.invoke(apc);
                String[] packages = pm.getPackagesForUid(uid);
                if (packages != null) {
                    for (String pkg : packages) {
                        if (pkg != null) {
                            out.add(pkg);
                        }
                    }
                }
            } catch (Throwable ignored) {
                // ignore this player only
            }
        }
        return out;
    }

    /**
     * Moves the players of {@code targetPkgs} towards the factor and every other player this
     * controller touched back to 1.0. Called on every engine tick; a {@code fadeMs} above zero
     * spreads the change over several ticks instead of jumping.
     */
    void apply(Context ctx, List<String> targetPkgs, int factor, int fadeMs) {
        applyLevel(ctx, targetPkgs, Math.max(0.05f, Math.min(0.8f, factor / 100f)), fadeMs);
    }

    /** Silence or duck every started media player (call / TTS states). */
    void applyToAll(Context ctx, float level, int fadeMs) {
        applyLevel(ctx, new ArrayList<>(startedMediaPackages(ctx)), level, fadeMs);
    }

    void applyLevel(Context ctx, List<String> targetPkgs, float targetLevel, int fadeMs) {
        if (!ensureApc()) {
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        Set<String> targets = new HashSet<>(targetPkgs);
        float target = Math.max(0f, Math.min(1f, targetLevel));
        int ramp = Math.max(150, Math.min(4000, fadeMs));

        Map<Integer, Object> desired = new LinkedHashMap<>();
        PackageManager pm = ctx.getPackageManager();
        for (Object apc : snapshot(ctx)) {
            try {
                if (!isStarted(apc)) {
                    continue;
                }
                // For call silence (target 0) include every started player, even one already
                // silenced by us; otherwise the slot would start restoring during the call.
                if (target > 0f && !audible(apc)) {
                    continue;
                }
                int uid = (Integer) getClientUid.invoke(apc);
                String[] packages = pm.getPackagesForUid(uid);
                if (packages == null || !intersects(packages, targets)) {
                    continue;
                }
                desired.put(playerId(apc), apc);
            } catch (Throwable ignored) {
                // ignore this player only
            }
        }

        for (Map.Entry<Integer, Object> entry : desired.entrySet()) {
            Slot slot = applied.get(entry.getKey());
            if (slot == null) {
                slot = new Slot(entry.getValue(), 1f);
                applied.put(entry.getKey(), slot);
            }
            slot.lastDesiredAt = now;
            rampTo(slot, target, now, ramp);
        }

        // Players that are no longer targets fade back to unity instead of jumping. A short
        // disappearance grace avoids whiplash when AudioService briefly reports them paused.
        for (Map.Entry<Integer, Slot> entry : applied.entrySet()) {
            if (desired.containsKey(entry.getKey())) {
                continue;
            }
            Slot slot = entry.getValue();
            if (now - slot.lastDesiredAt > 700) {
                rampTo(slot, 1f, now, ramp);
            }
        }

        fading = false;
        for (Iterator<Map.Entry<Integer, Slot>> it = applied.entrySet().iterator();
                it.hasNext(); ) {
            Slot slot = it.next().getValue();
            float level = advance(slot, now);
            if (slot.rampMs <= 0 || now - slot.rampStart >= slot.rampMs) {
                level = slot.target;
                if (Math.abs(slot.level - level) > 0.0005f || slot.target >= 0.999f) {
                    if (write(slot.apc, level)) {
                        slot.level = level;
                        slot.failures = 0;
                    } else {
                        slot.failures++;
                    }
                }
                if (level >= 0.999f && Math.abs(slot.level - 1f) < 0.001f) {
                    it.remove();
                } else if (slot.failures > 60) {
                    it.remove();
                }
            } else {
                fading = true;
                if (Math.abs(slot.level - level) > 0.0015f) {
                    if (write(slot.apc, level)) {
                        slot.level = level;
                        slot.failures = 0;
                    } else {
                        slot.failures++;
                    }
                }
            }
        }
    }

    private void rampTo(Slot slot, float target, long now, int ms) {
        if (Math.abs(slot.target - target) < 0.0005f) {
            return;
        }
        slot.from = slot.level;
        slot.target = target;
        slot.rampStart = now;
        slot.rampMs = ms;
    }

    /** Smootherstep: zero slope at both ends, so volume changes feel gradual. */
    private static float advance(Slot slot, long now) {
        if (slot.rampMs <= 0) {
            return slot.target;
        }
        float t = Math.max(0f, Math.min(1f,
                (now - slot.rampStart) / (float) slot.rampMs));
        float e = t * t * t * (t * (t * 6f - 15f) + 10f);
        return slot.from + (slot.target - slot.from) * e;
    }

    /** Restores every player this controller attenuated. */
    void clearAll() {
        for (Slot slot : applied.values()) {
            write(slot.apc, 1f);
        }
        applied.clear();
        fading = false;
    }

    /** Absolute per-player gain; 1.0 restores the player to its normal volume. */
    private boolean write(Object apc, float level) {
        try {
            Object proxy = getPlayerProxy.invoke(apc);
            if (proxy == null) {
                return false;
            }
            setVolume.invoke(proxy, clamp01(level));
            return true;
        } catch (Throwable t) {
            lastError = "duck:" + t.getClass().getSimpleName();
            return false;
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ------------------------------------------------------------------ internals

    private static boolean intersects(String[] packages, Set<String> targets) {
        for (String pkg : packages) {
            if (pkg != null && targets.contains(pkg)) {
                return true;
            }
        }
        return false;
    }

    private boolean isStarted(Object apc) throws Exception {
        return (Integer) getPlayerState.invoke(apc) == 2; // PLAYER_STATE_STARTED
    }

    /** @see DuckPolicy#countsAsPlaying */
    private boolean audible(Object apc, Set<Integer> focusUids) throws Exception {
        boolean started = isStarted(apc);
        boolean muted = isMutedPlayer(apc);
        boolean media = false;
        if (started && !muted) {
            try {
                AudioAttributes attr = (AudioAttributes) getAudioAttributes.invoke(apc);
                media = attr != null && attr.getUsage() == AudioAttributes.USAGE_MEDIA;
            } catch (Throwable ignored) {
                // unknown usage: do not gate on focus
            }
        }
        Boolean hasFocus = null;
        if (media && focusUids != null) {
            hasFocus = focusUids.contains((Integer) getClientUid.invoke(apc));
        }
        return DuckPolicy.countsAsPlaying(started, muted, media, hasFocus);
    }

    private boolean isMutedPlayer(Object apc) {        if (isMuted == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(isMuted.invoke(apc));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Not muted and its own gain is above zero (apps like Douyin may open muted). */
    private boolean audible(Object apc) {
        if (isMutedPlayer(apc)) {
            return false;
        }
        float volume = playerVolume(apc);
        return volume < 0f || volume > 0.02f;
    }

    /** Player gain via PlayerProxy#getVolume, or -1 when unavailable. */
    private float playerVolume(Object apc) {
        try {
            Object proxy = getPlayerProxy.invoke(apc);
            if (proxy == null) {
                return -1f;
            }
            if (getVolume != null) {
                try {
                    return ((Number) getVolume.invoke(proxy)).floatValue();
                } catch (Throwable ignored) {
                }
            }
            for (String name : new String[]{"mVolume", "mVolumeMultiplier", "mVol"}) {
                Object v = readField(proxy, name);
                if (v instanceof Number) {
                    return ((Number) v).floatValue();
                }
            }
        } catch (Throwable ignored) {
        }
        return -1f;
    }

    private int playerId(Object apc) {
        if (getPlayerInterfaceId != null) {
            try {
                return (Integer) getPlayerInterfaceId.invoke(apc);
            } catch (Throwable ignored) {
                // fall through to identity
            }
        }
        return System.identityHashCode(apc);
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }
}