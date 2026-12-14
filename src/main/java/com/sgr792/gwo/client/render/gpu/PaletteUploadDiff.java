package com.sgr792.gwo.client.render.gpu;

import java.nio.FloatBuffer;

/** Exact shadow of one GPU buffer, including writes made by detached model passes. */
final class PaletteUploadDiff {
    private final int[] bits;
    private int initialized;
    private int end;

    PaletteUploadDiff(int capacity) { bits = new int[capacity]; }

    int update(FloatBuffer source) {
        int size = source.remaining();
        if (size > bits.length) throw new IllegalArgumentException("Palette exceeds buffer capacity");
        int first = -1;
        end = 0;
        for (int i = 0; i < size; i++) {
            int value = Float.floatToRawIntBits(source.get(source.position() + i));
            if (i >= initialized || bits[i] != value) {
                if (first < 0) first = i;
                end = i + 1;
                bits[i] = value;
            }
        }
        initialized = Math.max(initialized, size);
        return first;
    }

    int end() { return end; }
    void clear() { initialized = 0; end = 0; }
}
