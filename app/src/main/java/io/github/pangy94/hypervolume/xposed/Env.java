package io.github.pangy94.hypervolume.xposed;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Method;

/** Process helpers for code running inside system_server. */
final class Env {

    private static final String TAG = "HyperVolume";

    private Env() {
    }

    static Context systemContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method current = activityThread.getMethod("currentActivityThread");
            Object thread = current.invoke(null);
            if (thread == null) {
                return null;
            }
            Method getSystemContext = activityThread.getMethod("getSystemContext");
            Object ctx = getSystemContext.invoke(thread);
            return ctx instanceof Context ? (Context) ctx : null;
        } catch (Throwable t) {
            Log.w(TAG, "systemContext() unavailable: " + t);
            return null;
        }
    }
}
