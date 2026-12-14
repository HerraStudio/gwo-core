package com.sgr792.gwo.entity.projectile;

/** Recoverable arrows expire after embedding, not at the hitscan-style bullet budget. */
final class ProjectileFlightLifetime {
    private ProjectileFlightLifetime() {}

    static boolean expired(int age, double distance, int maxTicks, double maxDistance, boolean recoverable) {
        return !recoverable && (age > maxTicks || distance >= maxDistance);
    }
}
