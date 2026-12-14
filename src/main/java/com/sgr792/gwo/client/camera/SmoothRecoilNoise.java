package com.sgr792.gwo.client.camera;

final class SmoothRecoilNoise {
    private final long seed;

    SmoothRecoilNoise(long seed) {
        this.seed = seed;
    }

    float sample(float t) {
        int x0 = fastFloor(t);
        int x1 = x0 + 1;
        float local = t - x0;
        float smooth = local * local * (3.0F - 2.0F * local);
        return lerp(randomValue(x0), randomValue(x1), smooth);
    }

    private float randomValue(int x) {
        long n = x * 49632L + seed * 325176L;
        n = (n << 13) ^ n;
        long result = n * (n * n * 15731L + 789221L) + 1376312589L;
        return 1.0F - ((result & 0x7fffffff) / 1073741824.0F);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static int fastFloor(float x) {
        return x >= 0.0F ? (int) x : (int) x - 1;
    }
}
