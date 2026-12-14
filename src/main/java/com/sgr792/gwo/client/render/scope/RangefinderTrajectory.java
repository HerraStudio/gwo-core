package com.sgr792.gwo.client.render.scope;

import com.sgr792.gwo.client.MagnifiedScopeOptics;
import com.sgr792.gwo.entity.projectile.ResolvedBallisticProfile;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Theoretical center trajectory at a plane perpendicular to the firing direction. No spread/lead. */
public final class RangefinderTrajectory {
    private static final int MAX_STEPS = 512;
    private RangefinderTrajectory() {}

    /** Medium is sampled at the end of a whole tick, exactly as BulletEntity does. -1 means unknown. */
    @FunctionalInterface public interface Medium { int at(Vec3 relativePosition); }

    public static Vec3 atRange(ResolvedBallisticProfile profile, Vec3 direction, double range,
                               boolean recoverable, Medium medium) {
        if (profile == null || !finite(direction) || direction.lengthSqr() < 1e-12
                || !Double.isFinite(range) || range < .05 || range > 1024
                || !Double.isFinite(profile.muzzleVelocityPerTick())
                || !Double.isFinite(profile.gravityPerTick())
                || !Double.isFinite(profile.maxDistance())) return null;
        Vec3 forward = direction.normalize();
        Vec3 position = Vec3.ZERO, velocity = forward.scale(profile.muzzleVelocityPerTick());
        double traveled = 0;
        int limit = recoverable ? MAX_STEPS : Math.min(MAX_STEPS, profile.maxLifeTicks());
        for (int tick = 1; tick <= limit; tick++) {
            if (!finite(velocity) || velocity.lengthSqr() < 1e-12
                    || !recoverable && traveled >= profile.maxDistance()) return null;
            Vec3 end = position.add(velocity);
            double before = position.dot(forward), after = end.dot(forward);
            if (after >= range && after > before) {
                Vec3 hit = position.add(velocity.scale((range - before) / (after - before)));
                return medium.at(hit) < 0 ? null : hit;
            }
            int water = medium.at(end);
            if (water < 0) return null;
            traveled += velocity.length();
            position = end;
            velocity = profile.velocityAfterTick(velocity, water > 0);
        }
        return null;
    }

    public static MagnifiedScopeOptics.Point project(Vec3 cameraRelative, Matrix4f view, Matrix4f projection) {
        if (!finite(cameraRelative) || view == null || projection == null) return null;
        Vector4f clip = new Vector4f((float) cameraRelative.x, (float) cameraRelative.y,
                (float) cameraRelative.z, 1).mul(view).mul(projection);
        if (!Float.isFinite(clip.w) || clip.w <= 1e-6F) return null;
        float x = clip.x / clip.w, y = clip.y / clip.w;
        return Float.isFinite(x) && Float.isFinite(y) ? new MagnifiedScopeOptics.Point(x, y) : null;
    }

    private static boolean finite(Vec3 value) {
        return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }
}
