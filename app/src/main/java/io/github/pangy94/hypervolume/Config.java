package io.github.pangy94.hypervolume;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal configuration, matching the 2.0.0 feature set: one master switch and one ducking
 * setting. No scenes, no per-app list, no learning, no app filter, no volume guard.
 */
public final class Config {

    public static final int VERSION = 8;

    public int version = VERSION;
    public boolean enabled = true;
    public int nonce = 0;
    public Duck duck = new Duck();
    /** Empty = duck every app; otherwise only these packages may be ducked. */
    public final List<String> onlyApps = new ArrayList<>();
    public int pollMs = 800;

    public static final class Duck {
        public boolean enabled = true;
        /** Remaining gain of the background players, 5-80 percent (relative, not system volume). */
        public int factor = 30;
        public int rampMs = 1000;
        /** WeChat voice / announcement / call: duplicate all other media to 0. */
        public boolean zeroVoice = false;
    }

    public static Config defaults() {
        return new Config();
    }

    public static Config parse(String raw) throws JSONException {
        if (raw == null || raw.trim().isEmpty()) {
            return defaults();
        }
        return parse(new JSONObject(raw));
    }

    public static Config parse(JSONObject o) {
        Config c = new Config();
        c.version = o.optInt("v", VERSION);
        c.enabled = o.optBoolean("enabled", true);
        c.nonce = o.optInt("nonce", 0);
        c.pollMs = clamp(o.optInt("poll", 800), 400, 3000);
        JSONArray a = o.optJSONArray("apps");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                String pkg = a.optString(i, "");
                if (!pkg.isEmpty() && !c.onlyApps.contains(pkg)) {
                    c.onlyApps.add(pkg);
                }
            }
        }
        JSONObject d = o.optJSONObject("duck");
        if (d != null) {
            c.duck.enabled = d.optBoolean("on", true);
            c.duck.factor = clamp(d.optInt("factor", 30), 5, 80);
            c.duck.rampMs = clamp(d.optInt("ramp", 1000), 0, 1600);
            c.duck.zeroVoice = d.optBoolean("zeroVoice", false);
        }
        return c;
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("v", VERSION);
            o.put("enabled", enabled);
            o.put("nonce", nonce);
            o.put("poll", pollMs);
            JSONObject d = new JSONObject();
            d.put("on", duck.enabled);
            d.put("factor", duck.factor);
            d.put("ramp", duck.rampMs);
            d.put("zeroVoice", duck.zeroVoice);
            o.put("duck", d);
            JSONArray apps = new JSONArray();
            for (String pkg : onlyApps) {
                apps.put(pkg);
            }
            o.put("apps", apps);
            return o.toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
