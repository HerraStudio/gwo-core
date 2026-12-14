package com.sgr792.gwo.melee;

import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared client prediction and authoritative server target selection. */
public final class MeleeTargeting {
    private static final double TARGET_BOUNDS_PADDING = 0.10D;

    private MeleeTargeting() {
    }

    public static LivingEntity findTarget(LivingEntity attacker, double range, float angleDegrees) {
        List<LivingEntity> targets = findTargets(attacker, range, angleDegrees);
        return targets.isEmpty() ? null : targets.getFirst();
    }

    /** Returns every valid target in the configured swing volume, nearest first. */
    public static List<LivingEntity> findTargets(LivingEntity attacker, double range, float angleDegrees) {
        if (attacker == null || attacker.level() == null || range <= 0.0D) return List.of();
        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getLookAngle().normalize();
        AABB search = attacker.getBoundingBox().expandTowards(look.scale(range)).inflate(range);
        return attacker.level().getEntitiesOfClass(LivingEntity.class, search,
                        candidate -> validCandidate(attacker, candidate))
                .stream()
                .filter(candidate -> withinCone(eye, look, candidate.getBoundingBox(), range, angleDegrees))
                .filter(attacker::hasLineOfSight)
                .sorted(Comparator.comparingDouble(candidate -> distanceToBoundsSquared(
                        eye, candidate.getBoundingBox())))
                .toList();
    }

    static boolean withinCone(Vec3 eye, Vec3 look, AABB bounds, double range, float angleDegrees) {
        if (eye == null || look == null || bounds == null || range <= 0.0D) return false;
        Vec3 direction = look.normalize();
        AABB padded = bounds.inflate(TARGET_BOUNDS_PADDING);
        Vec3 closest = closestPoint(eye, padded);
        Vec3 eyeOffset = closest.subtract(eye);
        double distance = eyeOffset.length();
        if (distance > range) return false;
        if (distance <= 1.0E-6D) return true;

        // Evaluate the melee angle from a virtual origin one configured range
        // behind the attacker. This gives a rifle swing useful width at
        // arm's length while the eye-to-target check above still enforces the
        // authored reach exactly.
        if (direction.dot(eyeOffset) < 0.0D) return false;
        Vec3 coneOrigin = eye.subtract(direction.scale(range));
        Vec3 coneOffset = closest.subtract(coneOrigin);
        double coneDistance = coneOffset.length();
        if (coneDistance <= 1.0E-6D) return false;
        double halfAngle = Math.toRadians(Math.clamp(angleDegrees, 0.0F, 180.0F) * 0.5D);
        return direction.dot(coneOffset.scale(1.0D / coneDistance)) >= Math.cos(halfAngle);
    }

    private static boolean validCandidate(LivingEntity attacker, LivingEntity candidate) {
        return candidate != null && candidate != attacker && candidate.isAlive()
                && !candidate.isSpectator() && candidate.isAttackable();
    }

    private static double distanceToBoundsSquared(Vec3 point, AABB bounds) {
        return closestPoint(point, bounds).distanceToSqr(point);
    }

    private static Vec3 closestPoint(Vec3 point, AABB bounds) {
        return new Vec3(
                Math.clamp(point.x, bounds.minX, bounds.maxX),
                Math.clamp(point.y, bounds.minY, bounds.maxY),
                Math.clamp(point.z, bounds.minZ, bounds.maxZ));
    }
}
