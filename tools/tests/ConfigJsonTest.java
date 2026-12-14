import io.github.pangy94.hypervolume.Config;

import org.json.JSONException;
import org.json.JSONObject;

/** JSON round-trip and clamping tests for the minimal (2.0.0-style) configuration. */
public class ConfigJsonTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        Config defaults = Config.defaults();
        check("defaults: enabled", defaults.enabled);
        check("defaults: duck on", defaults.duck.enabled);
        check("defaults: factor 30", defaults.duck.factor == 30);
        check("defaults: ramp 1000", defaults.duck.rampMs == 1000);
        check("defaults: poll 800", defaults.pollMs == 800);

        Config round = Config.parse(defaults.toJson());
        check("round trip: enabled", round.enabled == defaults.enabled);
        check("round trip: factor", round.duck.factor == defaults.duck.factor);
        check("round trip: ramp", round.duck.rampMs == defaults.duck.rampMs);

        check("null json -> defaults", Config.parse((String) null).enabled);
        check("empty object -> defaults", Config.parse("{}").duck.enabled);

        String legacy = "{\"v\":9,\"enabled\":false,\"nonce\":9,\"guard\":true,"
                + "\"apps\":{\"mode\":2,\"list\":[\"a.b\"]},"
                + "\"duck\":{\"on\":false,\"factor\":55,\"ramp\":100}}";
        Config old = Config.parse(legacy);
        check("legacy: enabled false kept", !old.enabled);
        check("legacy: unknown sections ignored", old.duck.factor == 55);
        check("legacy: duck disabled kept", !old.duck.enabled);
        check("legacy: nonce kept", old.nonce == 9);

        Config low = Config.parse("{\"duck\":{\"factor\":1,\"ramp\":-5},\"poll\":10}");
        check("clamp factor low", low.duck.factor == 5);
        check("clamp ramp low", low.duck.rampMs == 0);
        check("clamp poll low", low.pollMs == 400);

        Config high = Config.parse("{\"duck\":{\"factor\":999,\"ramp\":9999},\"poll\":99999}");
        check("clamp factor high", high.duck.factor == 80);
        check("clamp ramp high", high.duck.rampMs == 1600);
        check("clamp poll high", high.pollMs == 3000);

        JSONObject json = new JSONObject(defaults.toJson());
        check("json has version", json.getInt("v") == Config.VERSION);
        check("json has duck object", json.getJSONObject("duck").getBoolean("on"));
        check("json has apps section", json.has("apps"));
        check("apps empty by default", json.getJSONArray("apps").length() == 0);
        Config withApps = Config.parse("{\"apps\":[\"com.a\",\"com.b\"]}");
        check("apps parsed", withApps.onlyApps.size() == 2
                && withApps.onlyApps.contains("com.a"));
        Config zero = Config.parse("{\"duck\":{\"zeroVoice\":true}}");
        check("zeroVoice parsed", zero.duck.zeroVoice);

        boolean rejected = false;
        try {
            Config.parse("{not json");
        } catch (JSONException e) {
            rejected = true;
        }
        check("invalid json rejected", rejected);

        System.out.println();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
        System.out.println("CONFIG_JSON_OK");
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }
}
