package com.sgr792.gwo.client.render.warmup;

import java.util.HashMap;
import java.util.Map;

/**
 * Soft admission budget. Removing a weapon request cannot release global caches, so it never
 * subtracts retained resources. Accounting is reset only with an actual resource reload.
 */
final class WarmupMemoryBudget {
    private final Map<String, Long> textures = new HashMap<>();
    private long textureBytes;

    void texture(String id, long rgbaBytes) {
        if (id != null && rgbaBytes > 0) {
            Long previous = textures.put(id, rgbaBytes);
            textureBytes += rgbaBytes - (previous == null ? 0 : previous);
        }
    }
    long textureBytes() { return textureBytes; }
    int textures() { return textures.size(); }
    boolean admit(long geometryBytes, long budgetBytes) {
        return geometryBytes + textureBytes() < budgetBytes;
    }
    void clear() { textures.clear(); textureBytes = 0; }

    /** RGBA8 size inferred from real GL dimensions, including levels actually allocated. */
    static long rgbaBytes(int width, int height) {
        if (width <= 0 || height <= 0) return 0;
        return Math.multiplyExact(Math.multiplyExact((long) width, height), 4L);
    }
}
