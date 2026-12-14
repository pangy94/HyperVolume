package io.github.pangy94.hypervolume;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

/** App-side persistence: the module app owns the configuration. */
public final class ConfigStore {

    private ConfigStore() {
    }

    public static SharedPreferences prefs(Context ctx) {
        Context de = ctx.createDeviceProtectedStorageContext();
        return de.getSharedPreferences(Bridge.PREFS, Context.MODE_PRIVATE);
    }

    public static Config load(Context ctx) {
        String json = prefs(ctx).getString(Bridge.PREF_CONFIG, null);
        try {
            return Config.parse(json);
        } catch (JSONException e) {
            return Config.defaults();
        }
    }

    public static void save(Context ctx, Config cfg) {
        prefs(ctx).edit().putString(Bridge.PREF_CONFIG, cfg.toJson()).apply();
        try {
            ctx.getContentResolver().notifyChange(Bridge.CONFIG_URI, null);
        } catch (Throwable ignored) {
            // No observers yet (first launch) - harmless.
        }
    }

    public static void recordHeartbeat(Context ctx, String note) {
        prefs(ctx)
                .edit()
                .putLong(Bridge.PREF_HEARTBEAT, System.currentTimeMillis())
                .putString(Bridge.PREF_HOOK_NOTE, note == null ? "" : note)
                .apply();
    }

    public static long lastHeartbeat(Context ctx) {
        return prefs(ctx).getLong(Bridge.PREF_HEARTBEAT, 0L);
    }

    public static String hookNote(Context ctx) {
        return prefs(ctx).getString(Bridge.PREF_HOOK_NOTE, "");
    }

    /** Learned per-app media volumes written by system_server into Settings.System. */
    public static org.json.JSONObject learned(Context ctx) {
        try {
            String raw = android.provider.Settings.System.getString(
                    ctx.getContentResolver(), Bridge.SETTINGS_LEARNED);
            if (raw != null && !raw.isEmpty()) {
                return new org.json.JSONObject(raw);
            }
        } catch (Throwable ignored) {
        }
        return new org.json.JSONObject();
    }
}
