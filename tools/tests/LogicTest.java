import io.github.pangy94.hypervolume.DuckPolicy;

import java.util.LinkedHashMap;
import java.util.Map;

/** Pure decision-table tests for the only rule of the module. */
public class LogicTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        long now = 1_000_000L;
        long min = DuckPolicy.MIN_PLAY_MS;

        DuckPolicy.Result empty = DuckPolicy.decide(new LinkedHashMap<>(), now, min);
        check("empty: no primary", empty.primary == null && empty.targets.isEmpty());

        Map<String, Long> one = map("com.tencent.qqmusic", now - 10_000);
        DuckPolicy.Result single = DuckPolicy.decide(one, now, min);
        check("single player: no duck", single.targets.isEmpty());
        check("single player: is primary", "com.tencent.qqmusic".equals(single.primary));

        Map<String, Long> musicFirst = map("com.tencent.qqmusic", now - 10_000);
        musicFirst.put("com.ss.android.ugc.aweme", now - 2000);
        DuckPolicy.Result two = DuckPolicy.decide(musicFirst, now, min);
        check("two players: newest is primary",
                "com.ss.android.ugc.aweme".equals(two.primary));
        check("two players: music ducked",
                two.targets.size() == 1 && two.targets.contains("com.tencent.qqmusic"));

        Map<String, Long> justStarted = map("com.tencent.qqmusic", now - 10_000);
        justStarted.put("com.ss.android.ugc.aweme", now - 100);
        DuckPolicy.Result blip = DuckPolicy.decide(justStarted, now, min);
        check("new player within minPlayMs is ignored", blip.targets.isEmpty());
        check("blip: old player remains primary",
                "com.tencent.qqmusic".equals(blip.primary));

        Map<String, Long> three = map("com.tencent.qqmusic", now - 20_000);
        three.put("com.tencent.tmgp.osgame", now - 12_000);
        three.put("tv.danmaku.bili", now - 2_000);
        DuckPolicy.Result multi = DuckPolicy.decide(three, now, min);
        check("three players: newest primary", "tv.danmaku.bili".equals(multi.primary));
        check("three players: two ducked", multi.targets.size() == 2);
        check("primary never ducked", !multi.targets.contains(multi.primary));

        Map<String, Long> resumed = map("com.tencent.qqmusic", now - 5_000);
        DuckPolicy.Result alone = DuckPolicy.decide(resumed, now, min);
        check("after the foreground player stops only music remains", alone.targets.isEmpty());

        Map<String, Long> tie = new LinkedHashMap<>();
        tie.put("a", now - 5_000);
        tie.put("b", now - 5_000);
        DuckPolicy.Result tieResult = DuckPolicy.decide(tie, now, min);
        check("tie: later insertion wins", "b".equals(tieResult.primary));
        check("tie: one target", tieResult.targets.size() == 1);

        Map<String, Long> zeroMin = map("a", now);
        zeroMin.put("b", now - 1);
        check("minPlayMs=0 accepts fresh players",
                DuckPolicy.decide(zeroMin, now, 0).targets.size() == 1);

        Map<String, Long> singleFresh = map("a", now);
        check("single fresh player with minPlayMs=0 still not ducked",
                DuckPolicy.decide(singleFresh, now, 0).targets.isEmpty());

        check("audible media player with focus counts",
                DuckPolicy.countsAsPlaying(true, false, true, Boolean.TRUE));
        check("media player without focus still counts (HyperOS multi-audio)",
                DuckPolicy.countsAsPlaying(true, false, true, Boolean.FALSE));
        check("media player counts when focus is unknown",
                DuckPolicy.countsAsPlaying(true, false, true, null));
        check("non-media player counts regardless of focus",
                DuckPolicy.countsAsPlaying(true, false, false, Boolean.FALSE));
        check("framework-muted player never counts",
                !DuckPolicy.countsAsPlaying(true, true, true, Boolean.TRUE)
                        && !DuckPolicy.countsAsPlaying(true, true, false, null));
        check("stopped player never counts",
                !DuckPolicy.countsAsPlaying(false, false, true, Boolean.TRUE)
                        && !DuckPolicy.countsAsPlaying(false, false, false, null));

        System.out.println();
        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
        System.out.println("LOGIC_OK");
    }

    private static Map<String, Long> map(String pkg, long startedAt) {
        Map<String, Long> map = new LinkedHashMap<>();
        map.put(pkg, startedAt);
        return map;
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
