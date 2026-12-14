package com.sgr792.gwo.client.render.fx;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/**
 * Shares a beam sample across passes and reuses stationary rays within a tick.
 *
 * <p>The emitter is deliberately not cached: every render pass still starts at its exact
 * {@code tag_laser} pose. Only the expensive world hit query is shared by ordinary,
 * magnified-scope, and third-person presentation passes.</p>
 */
final class LaserHitCache {
    private static final long RETAIN_TICKS = 40L;
    private static final double MAX_HIT_DISTANCE_DELTA = 4.0D;

    private final Map<String, Entry> entries = new HashMap<>();
    private long lastPruneTick = Long.MIN_VALUE;

    Sample get(String key, long tick, float partialTick, long frame,
               Vec3 start, Vec3 direction, float range) {
        Entry entry = entries.get(key);
        if (entry == null || entry.tick != tick) return null;
        // A previous miss can cross an edge with arbitrarily small motion. Share the
        // query across passes of one frame, then only reuse it for an unchanged ray.
        if (entry.lastFrame != frame && (entry.current.frameOnly()
                || !entry.sameRay(start, direction, range))) return null;
        entry.lastFrame = frame;
        if (entry.current.hit()) {
            entry.lastUsedTick = tick;
            return new Sample(entry.current.distance(), entry.current.normal(), true);
        }
        return get(key, tick, partialTick);
    }

    void put(String key, long tick, Hit hit, long frame, Vec3 start, Vec3 direction, float range) {
        put(key, tick, hit);
        Entry entry = entries.get(key);
        if (entry == null) return;
        // Do not interpolate a new ray against the old ray's collision distance.
        if (!entry.sameRay(start, direction, range)) {
            entry.previous = entry.current;
        }
        entry.start = start;
        entry.direction = direction;
        entry.range = range;
        entry.lastFrame = frame;
    }

    Sample get(String key, long tick, float partialTick) {
        Entry entry = entries.get(key);
        if (entry == null || entry.tick != tick) return null;
        entry.lastUsedTick = tick;
        return interpolate(entry.previous, entry.current, partialTick);
    }

    void put(String key, long tick, Hit hit) {
        if (key == null || key.isBlank() || hit == null || !Double.isFinite(hit.distance())) return;
        Entry entry = entries.computeIfAbsent(key, ignored -> new Entry());
        Hit previous = entry.current != null && entry.tick == tick - 1L ? entry.current : hit;
        entry.previous = previous;
        entry.current = hit;
        entry.tick = tick;
        entry.lastUsedTick = tick;
        prune(tick);
    }

    void clear() {
        entries.clear();
        lastPruneTick = Long.MIN_VALUE;
    }

    int size() {
        return entries.size();
    }

    private void prune(long tick) {
        if (lastPruneTick != Long.MIN_VALUE && tick >= lastPruneTick
                && tick - lastPruneTick < RETAIN_TICKS) return;
        lastPruneTick = tick;
        Iterator<Entry> iterator = entries.values().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (tick < entry.lastUsedTick || tick - entry.lastUsedTick > RETAIN_TICKS) {
                iterator.remove();
            }
        }
    }

    private static Sample interpolate(Hit previous, Hit current, float partialTick) {
        if (current == null) return null;
        if (previous == null || !canInterpolate(previous, current)) {
            return new Sample(current.distance(), current.normal(), current.hit());
        }
        double alpha = Float.isFinite(partialTick) ? Math.clamp(partialTick, 0.0F, 1.0F) : 1.0D;
        double distance = previous.distance() + (current.distance() - previous.distance()) * alpha;
        return new Sample(distance, current.normal(), current.hit());
    }

    private static boolean canInterpolate(Hit previous, Hit current) {
        if (previous.hit() != current.hit()) return false;
        if (!sameNormal(previous.normal(), current.normal())) return false;
        return !current.hit()
                || Math.abs(previous.distance() - current.distance()) <= MAX_HIT_DISTANCE_DELTA;
    }

    private static boolean sameNormal(Vec3 first, Vec3 second) {
        if (first == null || second == null) return first == second;
        return first.distanceToSqr(second) < 1.0E-9D;
    }

    record Hit(double distance, Vec3 normal, boolean hit, boolean frameOnly) {
        Hit(double distance, Vec3 normal, boolean hit) {
            this(distance, normal, hit, false);
        }
    }

    record Sample(double distance, Vec3 normal, boolean hit) {
    }

    private static final class Entry {
        private long tick = Long.MIN_VALUE;
        private long lastUsedTick = Long.MIN_VALUE;
        private Hit previous;
        private Hit current;
        private Vec3 start;
        private Vec3 direction;
        private float range;
        private long lastFrame = Long.MIN_VALUE;

        private boolean sameRay(Vec3 origin, Vec3 axis, float length) {
            return start != null && range == length
                    && start.distanceToSqr(origin) <= 1.0E-12D
                    && direction.distanceToSqr(axis) <= 1.0E-12D;
        }
    }
}
