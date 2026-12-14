package io.github.pangy94.hypervolume;

import android.net.Uri;
import android.os.Process;

/** Contract shared by the module UI (app process) and the hook (system_server). */
public final class Bridge {

    /** Module package name, shared with the hook. */
    public static final String PKG = "io.github.pangy94.hypervolume";

    /** ContentProvider authority that serves the configuration JSON to system_server. */
    public static final String AUTHORITY = "io.github.pangy94.hypervolume.config";

    public static final Uri CONFIG_URI = Uri.parse("content://" + AUTHORITY + "/config");

    /** ContentResolver#call method used by the hook to report that it is alive. */
    public static final String METHOD_HEARTBEAT = "heartbeat";

    public static final String KEY_JSON = "json";

    /** App-private preferences (device protected storage). */
    public static final String PREFS = "multi_volume_cfg";
    public static final String PREF_CONFIG = "config_json";
    public static final String PREF_HEARTBEAT = "hook_heartbeat_ms";
    public static final String PREF_HOOK_NOTE = "hook_note";
    public static final String PREF_LAST_APPLIED = "last_applied";

    /** Settings.System keys: written by system_server, read by the UI for diagnostics. */
    public static final String SETTINGS_LEARNED = "multi_volume_learned_v1";
    public static final String SETTINGS_DIAG = "multi_volume_diag_v1";
    public static final String SETTINGS_LOG = "multi_volume_log_v1";

    public static final String VERSION_NAME = "3.3.0";
    public static final int VERSION_CODE = 77;

    private Bridge() {
    }

    /**
     * Only the module itself, system_server (uid 1000), root and adb shell may read the
     * configuration. The provider is exported because system_server lives in another process.
     */
    public static boolean isTrustedCaller(int uid) {
        return uid == Process.SYSTEM_UID
                || uid == Process.ROOT_UID
                || uid == Process.SHELL_UID
                || uid == Process.myUid();
    }
}
