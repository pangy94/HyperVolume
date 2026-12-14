package io.github.pangy94.hypervolume.xposed;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/** Installs the (deliberately tiny) set of hooks the module needs. */
final class HookInstaller {

    private static final String TAG = "HyperVolume";
    /** Non-zero while a user-style relative volume adjustment is executing. */
    private static final ThreadLocal<Integer> VOLUME_ADJUST_DEPTH =
            ThreadLocal.withInitial(() -> 0);

    private HookInstaller() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        Engine.boot(module);
        installAudioServiceContextHook(module, classLoader);
    }

    /**
     * Captures the AudioService {@link Context} so the engine can talk to the
     * ContentProvider and AudioManager. Each constructor is hooked defensively: a
     * signature that changed in a ROM update must not abort the other attempts.
     */
    private static void installVolumeGuard(XposedModule module, Class<?> owner, String idPrefix) {
        int index = 0;
        for (Method m : owner.getDeclaredMethods()) {
            if (!"setStreamVolume".equals(m.getName()) || m.getParameterCount() < 3) {
                continue;
            }
            final int hookId = index++;
            try {
                module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId(idPrefix + "-set-volume-" + hookId)
                        .intercept(chain -> {
                            List<Object> args = chain.getArgs();
                            Object first = args.isEmpty() ? null : args.get(0);
                            if (first instanceof Integer
                                    && (Integer) first == android.media.AudioManager.STREAM_MUSIC
                                    && !canChangeMediaVolume()
                                    && VOLUME_ADJUST_DEPTH.get() == 0) {
                                Engine.noteVolumeBlocked();
                                return null;
                            }
                            return chain.proceed();
                        });
                module.deoptimize(m);
            } catch (Throwable t) {
                module.log(Log.WARN, TAG, idPrefix + " setStreamVolume hook failed", t);
            }
        }
    }

    /**
     * Relative adjustments (volume keys, in-app swipe gestures) arrive through
     * adjustStreamVolume/adjustSuggestedStreamVolume, which internally calls
     * setStreamVolume. Mark that call chain so the guard does not mistake it for an
     * app forcing an absolute volume.
     */
    private static void installAdjustGuard(XposedModule module, Class<?> owner, String idPrefix) {
        int index = 0;
        for (Method m : owner.getDeclaredMethods()) {
            String name = m.getName();
            if (!"adjustStreamVolume".equals(name)
                    && !"adjustSuggestedStreamVolume".equals(name)) {
                continue;
            }
            final int hookId = index++;
            try {
                module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId(idPrefix + "-adjust-" + hookId)
                        .intercept(chain -> {
                            int depth = VOLUME_ADJUST_DEPTH.get();
                            VOLUME_ADJUST_DEPTH.set(depth + 1);
                            try {
                                return chain.proceed();
                            } finally {
                                VOLUME_ADJUST_DEPTH.set(depth);
                            }
                        });
                module.deoptimize(m);
            } catch (Throwable t) {
                module.log(Log.WARN, TAG, idPrefix + " adjust hook failed", t);
            }
        }
    }

    private static boolean canChangeMediaVolume() {
        int uid = android.os.Binder.getCallingUid();
        if (uid == 0 || uid == 1000 || uid == 2000) {
            return true;
        }
        try {
            android.content.Context ctx = systemContext();
            if (ctx == null) {
                return false;
            }
            String[] pkgs = ctx.getPackageManager().getPackagesForUid(uid);
            if (pkgs != null) {
                for (String pkg : pkgs) {
                    if ("com.android.systemui".equals(pkg)
                            || "com.android.settings".equals(pkg)
                            || "com.miui.settings".equals(pkg)
                            || "com.miui.home".equals(pkg)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static android.content.Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            return (android.content.Context) at.getMethod("getSystemContext").invoke(thread);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void installAudioServiceContextHook(XposedModule module, ClassLoader classLoader) {
        try {
            Class<?> audioService = classLoader.loadClass("com.android.server.audio.AudioService");
            int hooked = 0;
            for (Constructor<?> constructor : audioService.getDeclaredConstructors()) {
                try {
                    module.hook(constructor)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .setId("audio-service-ctor-" + hooked)
                            .intercept(chain -> {
                                for (Object arg : chain.getArgs()) {
                                    if (arg instanceof Context) {
                                        Engine.provideContext((Context) arg);
                                        break;
                                    }
                                }
                                Engine.provideAudioService(chain.getThisObject());
                                return chain.proceed();
                            });
                    hooked++;
                } catch (Throwable t) {
                    module.log(Log.WARN, TAG, "AudioService constructor hook failed", t);
                }
            }
            module.log(Log.INFO, TAG, "AudioService context hooks installed: " + hooked
                    + " of " + audioService.getDeclaredConstructors().length);

            // Second chance: if the module loads after AudioService was constructed, grab the
            // instance from systemReady() instead.
            try {
                Method systemReady = audioService.getDeclaredMethod("systemReady");
                module.hook(systemReady)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId("audio-service-system-ready")
                        .intercept(chain -> {
                            Engine.provideAudioService(chain.getThisObject());
                            return chain.proceed();
                        });
                module.log(Log.INFO, TAG, "AudioService.systemReady hook installed");
            } catch (Throwable t) {
                module.log(Log.WARN, TAG, "AudioService.systemReady hook failed", t);
            }

            // Third chance (also after hot reload, when no constructor runs any more): capture
            // the instance the first time anyone reads a stream volume through AudioManager.
            try {
                Method getStreamVolume = audioService.getDeclaredMethod("getStreamVolume", int.class);
                module.hook(getStreamVolume)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId("audio-service-get-volume")
                        .intercept(chain -> {
                            Engine.provideAudioService(chain.getThisObject());
                            return chain.proceed();
                        });
                module.deoptimize(getStreamVolume);
                module.log(Log.INFO, TAG, "AudioService.getStreamVolume hook installed");
            } catch (Throwable t) {
                module.log(Log.WARN, TAG, "AudioService.getStreamVolume hook failed", t);
            }

            // Some media apps (Douyin) force STREAM_MUSIC to 50% when they open or unmute.
            // Keep system volume under the user's control: only system UI, settings and shell
            // may write it; ordinary app writes are ignored while the module is enabled.
            installAdjustGuard(module, audioService, "audio-service");
            installVolumeGuard(module, audioService, "audio-service");
            try {
                Class<?> binderService = classLoader
                        .loadClass("com.android.server.audio.AudioService");
                installVolumeGuard(module, binderService, "audio-binder");
            } catch (Throwable t) {
                module.log(Log.WARN, TAG, "BinderService volume hook failed", t);
            }
        } catch (Throwable t) {
            module.log(Log.WARN, TAG,
                    "AudioService not hookable, falling back to ActivityThread context", t);
        }
    }
}
