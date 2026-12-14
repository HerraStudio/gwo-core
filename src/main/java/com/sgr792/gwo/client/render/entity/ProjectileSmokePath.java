package com.sgr792.gwo.client.render.entity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Distance-spaced samples of completed simulation steps, never a predicted future trajectory. */
final class ProjectileSmokePath {
    static final double SPACING = 0.35;
    static final double START_DISTANCE = 1.5;
    static final int MAX_PER_STEP = 12;
    private Vec3 previous;
    private double traveled;
    private double nextSample = START_DISTANCE;

    ProjectileSmokePath(Vec3 origin) { previous = origin; }

    List<Vec3> advance(Vec3 end) {
        Vec3 start = previous;
        previous = end;
        double length = start.distanceTo(end);
        if (!Double.isFinite(length) || length > 32) {
            // Do not bridge teleports or corrections with a long smoke streak.
            traveled = 0;
            nextSample = START_DISTANCE;
            return List.of();
        }
        if (length < 1.0E-8) return List.of();
        double finish = traveled + length;
        List<Vec3> samples = new ArrayList<>(MAX_PER_STEP);
        while (nextSample <= finish && samples.size() < MAX_PER_STEP) {
            samples.add(start.lerp(end, (nextSample - traveled) / length));
            nextSample += SPACING;
        }
        // Excess samples are dropped, not queued into the next tick.
        if (nextSample <= finish) nextSample += (Math.floor((finish - nextSample) / SPACING) + 1) * SPACING;
        traveled = finish;
        return samples;
    }
}
