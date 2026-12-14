package io.github.pangy94.hypervolume;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure decision table for the only feature of the module.
 *
 * <p>Rule: among the apps that are playing right now, the one that started playing most
 * recently is the "foreground" one and keeps its volume. Every other playing app is ducked.
 * With fewer than two players nothing is ducked (a single background player is left alone).</p>
 *
 * <p>Packages that started only a moment ago are ignored until they have been playing for
 * {@code minPlayMs}, so a notification or a key click cannot steal the foreground slot.</p>
 */
public final class DuckPolicy {

    public static final long MIN_PLAY_MS = 1200L;

    public static final class Result {
        public final String primary;
        public final List<String> targets;

        Result(String primary, List<String> targets) {
            this.primary = primary;
            this.targets = targets;
        }
    }

    private DuckPolicy() {
    }

    /**
     * Whether a STARTED player is really audible, and so may compete for the foreground slot.
     *
     * <p>Muted players produce no sound and are ignored. Audio focus is deliberately NOT
     * required: HyperOS allows several apps to play at once, and Douyin keeps its player
     * STARTED without holding focus, so gating on focus would silently disable ducking.</p>
     *
     * @param hasFocus kept for diagnostics; focus no longer affects the decision
     */
    public static boolean countsAsPlaying(boolean started, boolean muted, boolean media,
            Boolean hasFocus) {
        return started && !muted;
    }

    /**
     * @param startAt  package -> timestamp when it was first seen playing (monotonic)
     * @param now      current monotonic timestamp
     * @param minPlayMs how long a package must have been playing before it can be primary
     */
    public static Result decide(Map<String, Long> startAt, long now, long minPlayMs) {
        if (startAt == null || startAt.isEmpty()) {
            return new Result(null, Collections.emptyList());
        }
        // Preserve insertion order for deterministic tie-breaking: later insertion wins.
        Map<String, Long> active = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : startAt.entrySet()) {
            long started = entry.getValue() == null ? 0L : entry.getValue();
            if (now - started >= minPlayMs) {
                active.put(entry.getKey(), started);
            }
        }
        if (active.size() < 2) {
            String only = active.isEmpty() ? null : active.keySet().iterator().next();
            return new Result(only, Collections.emptyList());
        }
        String primary = null;
        long best = Long.MIN_VALUE;
        for (Map.Entry<String, Long> entry : active.entrySet()) {
            if (entry.getValue() >= best) {
                best = entry.getValue();
                primary = entry.getKey();
            }
        }
        List<String> targets = new ArrayList<>();
        for (String pkg : active.keySet()) {
            if (!pkg.equals(primary)) {
                targets.add(pkg);
            }
        }
        return new Result(primary, targets);
    }
}
