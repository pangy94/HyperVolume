package io.github.pangy94.hypervolume;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks the published GitHub releases for a newer build.
 *
 * Both the official Xposed repository and the personal GitHub repository are queried; the
 * newer release wins. Only the small release metadata JSON is fetched — the app never uploads
 * anything.
 */
public final class UpdateChecker {

    public static final String OFFICIAL_REPO = "Xposed-Modules-Repo/io.github.pangy94.hypervolume";
    public static final String PERSONAL_REPO = "pangy94/HyperVolume";
    public static final String DOWNLOAD_PAGE = "https://github.com/pangy94/HyperVolume/releases/latest";

    private static final String[] SOURCES = {
            "https://api.github.com/repos/" + OFFICIAL_REPO + "/releases/latest",
            "https://api.github.com/repos/" + PERSONAL_REPO + "/releases/latest",
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Latest published build, already parsed into comparable fields. */
    public static final class Release {
        public final int versionCode;
        public final String versionName;
        public final String tag;
        public final String pageUrl;
        public final String notes;

        Release(int versionCode, String versionName, String tag, String pageUrl, String notes) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.tag = tag;
            this.pageUrl = pageUrl;
            this.notes = notes == null ? "" : notes;
        }

        public boolean isNewerThanCurrent() {
            if (versionCode > 0) {
                return versionCode > Bridge.VERSION_CODE;
            }
            return compareVersionNames(versionName, Bridge.VERSION_NAME) > 0;
        }
    }

    public interface Callback {
        /** release is null when the check failed; message explains why. */
        void onResult(Release release, String message);
    }

    private UpdateChecker() {
    }

    /** Runs the network check off the main thread and delivers the result on it. */
    public static void check(Callback callback) {
        new Thread(() -> {
            Release found = null;
            String error = null;
            for (String url : SOURCES) {
                try {
                    Release release = fetch(url);
                    // Ask every repository and keep the newest release: the official
                    // Xposed repo may lag behind the personal GitHub releases.
                    if (release != null && (found == null || isNewerRelease(release, found))) {
                        found = release;
                    }
                } catch (Throwable t) {
                    error = t.getClass().getSimpleName();
                }
            }
            final Release result = found;
            final String message = result != null ? null
                    : (error == null ? "无法读取版本信息" : "网络错误：" + error);
            MAIN.post(() -> callback.onResult(result, message));
        }, "update-check").start();
    }

    /** Orders releases from different repositories; versionCode only breaks name ties. */
    static boolean isNewerRelease(Release candidate, Release current) {
        int byName = compareVersionNames(candidate.versionName, current.versionName);
        if (byName != 0) {
            return byName > 0;
        }
        return candidate.versionCode > current.versionCode;
    }

    private static Release fetch(String endpoint) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(8000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "HyperVolume/" + Bridge.VERSION_NAME);
        try {
            int code = conn.getResponseCode();
            if (code == 404) {
                // This repository has no release yet; let the caller try the next source.
                return null;
            }
            if (code != 200) {
                throw new IllegalStateException("HTTP " + code);
            }
            String body = read(conn.getInputStream());
            JSONObject o = new JSONObject(body);
            String tag = o.optString("tag_name", "");
            String name = o.optString("name", "");
            String page = o.optString("html_url", DOWNLOAD_PAGE);
            String notes = o.optString("body", "");

            int versionCode = 0;
            String versionName = "";
            // Official tags look like "77-3.3.0"; personal tags look like "v3.3.0".
            int dash = tag.indexOf('-');
            if (dash > 0) {
                String head = tag.substring(0, dash);
                if (isDigits(head)) {
                    versionCode = Integer.parseInt(head);
                    versionName = tag.substring(dash + 1);
                }
            }
            if (versionName.isEmpty()) {
                versionName = name.isEmpty() ? tag : name;
            }
            if (versionName.isEmpty()) {
                return null;
            }
            // Keep only the numeric part of a name like "HyperVolume 3.3.0".
            versionName = firstVersion(versionName);
            if (versionName.isEmpty()) {
                versionName = tag.startsWith("v") ? tag.substring(1) : tag;
            }
            return new Release(versionCode, versionName, tag, page, notes);
        } finally {
            conn.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        try (InputStream src = in;
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = src.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static String firstVersion(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') {
                int end = i;
                while (end < s.length()) {
                    char c = s.charAt(end);
                    if ((c >= '0' && c <= '9') || c == '.') {
                        end++;
                    } else {
                        break;
                    }
                }
                return s.substring(i, end).replaceAll("\\.+$", "");
            }
        }
        return "";
    }

    /** Numeric dotted comparison; returns >0 when a is newer than b. */
    static int compareVersionNames(String a, String b) {
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        int size = Math.max(left.length, right.length);
        for (int i = 0; i < size; i++) {
            int l = i < left.length ? num(left[i]) : 0;
            int r = i < right.length ? num(right[i]) : 0;
            if (l != r) {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    private static boolean isDigits(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unused")
    private static JSONArray unusedArray() {
        return new JSONArray();
    }
}
