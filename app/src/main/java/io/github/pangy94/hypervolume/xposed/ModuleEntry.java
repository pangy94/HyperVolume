package io.github.pangy94.hypervolume.xposed;

import android.util.Log;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * libxposed entry point. Referenced by {@code META-INF/xposed/java_init.list}.
 *
 * <p>Only system_server is in scope, so the module boots through
 * {@link #onSystemServerStarting} and never touches app processes.</p>
 */
public class ModuleEntry extends XposedModule {

    private static final String TAG = "HyperVolume";

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(Log.INFO, TAG, "module loaded: process=" + param.getProcessName()
                + " systemServer=" + param.isSystemServer()
                + " api=" + getApiVersion()
                + " framework=" + getFrameworkName() + " " + getFrameworkVersion());
    }

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        android.util.Log.i("MultiVolumeBoot", "onSystemServerStarting api=" + getApiVersion());
        long caps = getFrameworkProperties();
        log(Log.INFO, TAG, "system_server starting, api=" + getApiVersion()
                + ", caps=" + caps);
        if ((caps & XposedInterface.PROP_CAP_SYSTEM) == 0) {
            log(Log.WARN, TAG, "framework does not report PROP_CAP_SYSTEM; hooking may fail");
        }
        try {
            HookInstaller.install(this, param.getClassLoader());
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook installation failed", t);
        }
        Engine.boot(this);
    }

    /**
     * libxposed API 102 hot reload: the module APK can be updated without rebooting. The engine
     * is stopped here (old generation) and rebuilt in {@link #onHotReloaded}.
     */
    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        log(Log.INFO, TAG, "hot reload requested, stopping engine");
        try {
            Engine.shutdown();
        } catch (Throwable t) {
            log(Log.WARN, TAG, "engine shutdown failed", t);
        }
        return true;
    }

    @Override
    public void onHotReloaded(XposedModuleInterface.HotReloadedParam param) {
        log(Log.INFO, TAG, "hot reloaded, reinstalling hooks");
        try {
            for (XposedInterface.HookHandle handle : param.getOldHookHandles()) {
                try {
                    handle.unhook();
                } catch (Throwable ignored) {
                    // the framework may already have removed it
                }
            }
            HookInstaller.install(this, frameworkClassLoader());
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "reinstall after hot reload failed", t);
        }
    }

    private static ClassLoader frameworkClassLoader() {
        ClassLoader loader = ClassLoader.getSystemClassLoader();
        ClassLoader current = loader;
        while (current != null) {
            try {
                current.loadClass("com.android.server.audio.AudioService");
                return current;
            } catch (Throwable ignored) {
                current = current.getParent();
            }
        }
        return loader;
    }
}
