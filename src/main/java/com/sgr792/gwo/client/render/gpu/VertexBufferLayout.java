package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;

/** Validate both vertex bindings before submitting a non-indexed triangle list. */
final class VertexBufferLayout {
    private VertexBufferLayout() {}

    static void validate(GpuBuffer vertices, GpuBuffer skin, int[] ranges) {
        long count = vertices.size() / DefaultVertexFormat.ENTITY.getVertexSize();
        if (vertices.isClosed() || count % 3 != 0 || (ranges.length & 1) != 0)
            throw new IllegalArgumentException("Invalid GWO triangle list");
        if (skin != null && (skin.isClosed() || skin.size() != count * 8 * Float.BYTES))
            throw new IllegalArgumentException("GWO joint stream does not match vertex count");
        for (int i = 0; i < ranges.length; i += 2) {
            int start = ranges[i], length = ranges[i + 1];
            if (start < 0 || length < 1 || start % 3 != 0 || length % 3 != 0 || (long) start + length > count)
                throw new IllegalArgumentException("Invalid GWO triangle range");
        }
    }
}
