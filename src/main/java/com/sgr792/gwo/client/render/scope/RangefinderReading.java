package com.sgr792.gwo.client.render.scope;

import java.util.function.BiPredicate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pure range selection and loaded-chunk limits used by the client instrument. */
public final class RangefinderReading {
    private RangefinderReading() {}

    public static String text(double distance, double maximum) {
        return Double.isFinite(distance) && distance >= 0 && distance <= maximum
                ? Math.round(distance) + " m" : "---- m";
    }

    public static double nearest(Vec3 start, Vec3 end, double blockDistance, Iterable<AABB> targets) {
        double nearest = blockDistance;
        double limit = start.distanceTo(end);
        for (AABB box : targets) {
            var hit = box.clip(start, end);
            double distance = box.contains(start) ? 0.0 : hit.map(start::distanceTo).orElse(Double.NaN);
            if (Double.isFinite(distance) && distance <= limit
                    && (!Double.isFinite(nearest) || distance < nearest)) nearest = distance;
        }
        return nearest;
    }

    /** Traverse horizontal chunks without loading them; stop at the first unavailable boundary. */
    public static double loadedRange(Vec3 start, Vec3 direction, double maximum,
                                     BiPredicate<Integer, Integer> loaded) {
        int x = (int) Math.floor(start.x / 16.0);
        int z = (int) Math.floor(start.z / 16.0);
        if (!loaded.test(x, z)) return 0;
        int stepX = direction.x > 0 ? 1 : -1;
        int stepZ = direction.z > 0 ? 1 : -1;
        double dx = direction.x == 0 ? Double.POSITIVE_INFINITY : 16 / Math.abs(direction.x);
        double dz = direction.z == 0 ? Double.POSITIVE_INFINITY : 16 / Math.abs(direction.z);
        double tx = direction.x == 0 ? Double.POSITIVE_INFINITY
                : ((direction.x > 0 ? (x + 1) * 16.0 : x * 16.0) - start.x) / direction.x;
        double tz = direction.z == 0 ? Double.POSITIVE_INFINITY
                : ((direction.z > 0 ? (z + 1) * 16.0 : z * 16.0) - start.z) / direction.z;
        while (Math.min(tx, tz) < maximum) {
            double distance = Math.min(tx, tz);
            boolean crossX = tx <= tz;
            boolean crossZ = tz <= tx;
            if (crossX) { x += stepX; tx += dx; }
            if (crossZ) { z += stepZ; tz += dz; }
            if (!loaded.test(x, z)) return Math.max(0, distance - 0.001);
        }
        return maximum;
    }
}
