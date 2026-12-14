package com.sgr792.gwo.client.render.fx;

import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import java.util.Arrays;
import java.util.Locale;

/**
 * Allocation-free per-frame budget shared by transient weapon effects.
 *
 * <p>Local first-person, nearby third-person and distant third-person effects use separate
 * lanes so distant players cannot consume the quota reserved for the local weapon. This class
 * controls presentation only; projectile simulation, hit detection and network state never pass
 * through it.</p>
 */
public final class FxBudget {
    private static final long WINDOW_NANOS = 1_000_000_000L;
    private static final double NEAR_DISTANCE = 32.0D;

    private static final int KIND_COUNT = Kind.values().length;
    private static final int PRIORITY_COUNT = Priority.values().length;
    private static final int[] FRAME_TOTAL = new int[KIND_COUNT];
    private static final int[][] FRAME_LANES = new int[KIND_COUNT][PRIORITY_COUNT];
    private static final int[] REQUESTED = new int[KIND_COUNT];
    private static final int[] DRAWN = new int[KIND_COUNT];
    private static final int[] DROPPED = new int[KIND_COUNT];
    private static final int[] CULLED = new int[KIND_COUNT];
    private static final int[] LAST_REQUESTED = new int[KIND_COUNT];
    private static final int[] LAST_DRAWN = new int[KIND_COUNT];
    private static final int[] LAST_DROPPED = new int[KIND_COUNT];
    private static final int[] LAST_CULLED = new int[KIND_COUNT];

    private static long activeFrame = Long.MIN_VALUE;
    private static long windowStartedNanos = System.nanoTime();

    private FxBudget() {
    }

    public static void beginFrame() {
        beginFrame(RuntimeBonePoseCache.frameIndex());
    }

    static void beginFrame(long frame) {
        if (activeFrame == frame) return;
        activeFrame = frame;
        Arrays.fill(FRAME_TOTAL, 0);
        for (int[] lanes : FRAME_LANES) Arrays.fill(lanes, 0);
    }

    public static boolean allow(Kind kind, Priority priority,
                                double distanceSquared, boolean visible) {
        if (kind == null) return false;
        if (activeFrame == Long.MIN_VALUE) beginFrame();
        Priority safePriority = priority == null ? Priority.FAR_THIRD_PERSON : priority;
        int kindIndex = kind.ordinal();
        int priorityIndex = safePriority.ordinal();
        REQUESTED[kindIndex]++;

        if (!visible || distanceCulled(kind, safePriority, distanceSquared)) {
            CULLED[kindIndex]++;
            return false;
        }
        Limits limits = kind.limits;
        if (FRAME_TOTAL[kindIndex] >= limits.total()
                || FRAME_LANES[kindIndex][priorityIndex] >= limits.lane(safePriority)) {
            DROPPED[kindIndex]++;
            return false;
        }
        FRAME_TOTAL[kindIndex]++;
        FRAME_LANES[kindIndex][priorityIndex]++;
        DRAWN[kindIndex]++;
        return true;
    }

    public static Priority priority(boolean localFirstPerson, double distanceSquared) {
        if (localFirstPerson) return Priority.LOCAL_FIRST_PERSON;
        if (Double.isFinite(distanceSquared) && distanceSquared >= 0.0D
                && distanceSquared <= NEAR_DISTANCE * NEAR_DISTANCE) {
            return Priority.NEAR_THIRD_PERSON;
        }
        return Priority.FAR_THIRD_PERSON;
    }

    public static void clear() {
        activeFrame = Long.MIN_VALUE;
        windowStartedNanos = System.nanoTime();
        Arrays.fill(FRAME_TOTAL, 0);
        for (int[] lanes : FRAME_LANES) Arrays.fill(lanes, 0);
        Arrays.fill(REQUESTED, 0);
        Arrays.fill(DRAWN, 0);
        Arrays.fill(DROPPED, 0);
        Arrays.fill(CULLED, 0);
        Arrays.fill(LAST_REQUESTED, 0);
        Arrays.fill(LAST_DRAWN, 0);
        Arrays.fill(LAST_DROPPED, 0);
        Arrays.fill(LAST_CULLED, 0);
    }

    public static String debugLine() {
        roll(System.nanoTime());
        int requested = sum(LAST_REQUESTED);
        if (requested == 0) return "";
        return String.format(Locale.ROOT,
                "render.fx_budget: request=%d draw=%d drop=%d cull=%d %s",
                requested, sum(LAST_DRAWN), sum(LAST_DROPPED), sum(LAST_CULLED),
                detailLine());
    }

    static int frameDrawn(Kind kind) {
        return kind == null ? 0 : FRAME_TOTAL[kind.ordinal()];
    }

    private static boolean distanceCulled(Kind kind, Priority priority, double distanceSquared) {
        if (priority == Priority.LOCAL_FIRST_PERSON) return false;
        if (!Double.isFinite(distanceSquared) || distanceSquared < 0.0D) return true;
        double maxDistance = kind.limits.maxDistance();
        return distanceSquared > maxDistance * maxDistance;
    }

    private static void roll(long nowNanos) {
        if (nowNanos - windowStartedNanos < WINDOW_NANOS) return;
        System.arraycopy(REQUESTED, 0, LAST_REQUESTED, 0, KIND_COUNT);
        System.arraycopy(DRAWN, 0, LAST_DRAWN, 0, KIND_COUNT);
        System.arraycopy(DROPPED, 0, LAST_DROPPED, 0, KIND_COUNT);
        System.arraycopy(CULLED, 0, LAST_CULLED, 0, KIND_COUNT);
        Arrays.fill(REQUESTED, 0);
        Arrays.fill(DRAWN, 0);
        Arrays.fill(DROPPED, 0);
        Arrays.fill(CULLED, 0);
        windowStartedNanos = nowNanos;
    }

    private static String detailLine() {
        StringBuilder result = new StringBuilder(96);
        for (Kind kind : Kind.values()) {
            int index = kind.ordinal();
            if (LAST_REQUESTED[index] == 0) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(kind.name().toLowerCase(Locale.ROOT)).append('=')
                    .append(LAST_DRAWN[index]).append('/')
                    .append(LAST_REQUESTED[index]);
            int rejected = LAST_DROPPED[index] + LAST_CULLED[index];
            if (rejected > 0) result.append("(-").append(rejected).append(')');
        }
        return result.toString();
    }

    private static int sum(int[] values) {
        int result = 0;
        for (int value : values) result += value;
        return result;
    }

    public enum Kind {
        MUZZLE(new Limits(24, 12, 16, 6, 128.0D)),
        SMOKE(new Limits(12, 8, 8, 3, 96.0D)),
        TRACER(new Limits(128, 48, 80, 40, 256.0D)),
        SHELL(new Limits(32, 24, 16, 8, 96.0D));

        private final Limits limits;

        Kind(Limits limits) {
            this.limits = limits;
        }
    }

    public enum Priority {
        LOCAL_FIRST_PERSON,
        NEAR_THIRD_PERSON,
        FAR_THIRD_PERSON
    }

    private record Limits(int total, int local, int near, int far, double maxDistance) {
        private int lane(Priority priority) {
            return switch (priority) {
                case LOCAL_FIRST_PERSON -> local;
                case NEAR_THIRD_PERSON -> near;
                case FAR_THIRD_PERSON -> far;
            };
        }
    }
}
