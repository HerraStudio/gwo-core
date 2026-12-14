package com.sgr792.gwo.client.render.fx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Multiple expanding lobes, scaled by blast power without changing damage or exposure. */
final class GrenadeBlastLayout {
    enum Kind { FLASH, SMOKE, DUST, DEBRIS, BUBBLE }
    record Piece(Kind kind, Vec3 offset, Vec3 velocity, float size, int lifetime, int delay) {}

    static List<Piece> create(int quality, boolean water, Vec3 surfaceNormal, long seed, float power) {
        RandomSource random = RandomSource.create(seed);
        List<Piece> result = new ArrayList<>();
        if (!Float.isFinite(power) || power <= 0) return result;
        double radius = Math.clamp(power, .1F, 8F) * 1.6;
        if (water) {
            int count = quality == 2 ? 4 : quality == 1 ? 8 : 14;
            for (int i = 0; i < count; i++) {
                Vec3 dir = randomDirection(random);
                result.add(new Piece(Kind.BUBBLE, dir.scale(radius * .05),
                        dir.scale(radius * .045).add(0, .08, 0), .7F, 16, 0));
            }
            return result;
        }
        Vec3 normal = surfaceNormal == null ? Vec3.ZERO : surfaceNormal.normalize();
        int flashes = quality == 2 ? 1 : quality == 1 ? 3 : 7;
        for (int i = 0; i < flashes; i++) {
            Vec3 dir = spreadDirection(i, flashes, random, normal);
            Vec3 offset = normal.scale(radius * .10)
                    .add(i == 0 ? Vec3.ZERO : dir.scale(radius * (.34 + random.nextDouble() * .10)));
            result.add(new Piece(Kind.FLASH, offset, dir.scale(radius * .008),
                    (float) (radius * (i == 0 ? .32 : .15 + random.nextFloat() * .04)),
                    6 + random.nextInt(3), i == 0 ? 0 : 1 + i % 3));
        }
        int smoke = quality == 2 ? 3 : quality == 1 ? 6 : 12;
        for (int i = 0; i < smoke; i++) {
            Vec3 dir = spreadDirection(i, smoke, random, normal);
            result.add(new Piece(Kind.SMOKE, dir.scale(radius * .22).add(normal.scale(radius * .08)),
                    dir.scale(radius * (.045 + random.nextDouble() * .02)).add(normal.scale(radius * .012)),
                    (float) (radius * (.13 + random.nextFloat() * .04)), 26 + random.nextInt(9), 1 + i % 4));
        }
        if (surfaceNormal != null) {
            Vec3 tangent = Math.abs(normal.y) < .9 ? normal.cross(new Vec3(0, 1, 0)).normalize()
                    : normal.cross(new Vec3(1, 0, 0)).normalize();
            Vec3 bitangent = normal.cross(tangent);
            int dust = quality == 2 ? 2 : quality == 1 ? 6 : 12;
            double phase = random.nextDouble() * Math.PI * 2;
            for (int i = 0; i < dust; i++) {
                double angle = phase + Math.PI * 2 * i / dust;
                Vec3 radial = tangent.scale(Math.cos(angle)).add(bitangent.scale(Math.sin(angle)));
                result.add(new Piece(Kind.DUST, normal.scale(.10).add(radial.scale(radius * .06)),
                        radial.scale(radius * (.07 + random.nextDouble() * .025)).add(normal.scale(radius * .018)),
                        (float) (radius * .10), 20 + random.nextInt(7), 1 + i % 3));
            }
            int debris = quality == 2 ? 0 : quality == 1 ? 4 : 8;
            for (int i = 0; i < debris; i++) {
                Vec3 dir = outward(random, normal);
                result.add(new Piece(Kind.DEBRIS, normal.scale(.09),
                        dir.scale(.13 + random.nextDouble() * .12).add(normal.scale(.07)), .5F, 12 + random.nextInt(7), 0));
            }
        }
        return result;
    }

    private static Vec3 spreadDirection(int index, int count, RandomSource random, Vec3 normal) {
        if (normal.lengthSqr() < .5) {
            double y = 1 - 2.0 * (index + .5) / count;
            double a = index * Math.PI * (3 - Math.sqrt(5));
            double r = Math.sqrt(1 - y * y);
            return new Vec3(r * Math.cos(a), y, r * Math.sin(a));
        }
        Vec3 tangent = Math.abs(normal.y) < .9 ? normal.cross(new Vec3(0, 1, 0)).normalize()
                : normal.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 bitangent = normal.cross(tangent);
        double angle = Math.PI * 2 * (index + random.nextDouble() * .3) / count;
        return tangent.scale(Math.cos(angle)).add(bitangent.scale(Math.sin(angle)))
                .add(normal.scale(.2 + random.nextDouble() * .6)).normalize();
    }

    private static Vec3 randomDirection(RandomSource random) {
        Vec3 direction = new Vec3(random.nextDouble() - .5, random.nextDouble() - .5, random.nextDouble() - .5);
        return direction.lengthSqr() < 1e-8 ? new Vec3(0, 1, 0) : direction.normalize();
    }
    private static Vec3 outward(RandomSource random, Vec3 normal) {
        Vec3 dir = randomDirection(random);
        double inward = dir.dot(normal);
        return inward < 0 ? dir.subtract(normal.scale(2 * inward)) : dir;
    }

    static float opacity(Kind kind, float progress) {
        float p = Math.clamp(progress, 0, 1);
        if (kind == Kind.FLASH) return .9F * (1 - p);
        float strength = kind == Kind.DUST ? .42F : .55F;
        float fade = p <= .35F ? 1 : (1 - p) / .65F;
        return strength * Math.min(1, .8F + p * 2) * fade;
    }

    static final class Budget {
        private long tick = Long.MIN_VALUE;
        private int used;
        int claim(long now, int count, int quality) {
            if (now != tick) { tick = now; used = 0; }
            int maximum = quality == 2 ? 12 : quality == 1 ? 48 : 96;
            int granted = Math.max(0, Math.min(count, maximum - used));
            used += granted;
            return granted;
        }
    }
}
