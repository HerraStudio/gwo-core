package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.GltfModelCache;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.nio.ByteBuffer;
import java.util.*;

/** Share imported vertices only when all generated attributes (including Iris tangents) agree. */
final class WeightedMeshIndex {
    record Result(List<GltfModelCache.Vertex> vertices, int[] sourceCorners, int[] indices) {}

    static Result build(List<GltfModelCache.Vertex> corners, ByteBuffer data, int stride) {
        // Most shared corners have identical generated attributes. Compare them in place
        // and allocate a full attribute key only for a vertex with a seam.
        var firstSlots = new Reference2IntOpenHashMap<GltfModelCache.Vertex>();
        firstSlots.defaultReturnValue(-1);
        Map<Key, Integer> seamSlots = new HashMap<>();
        List<GltfModelCache.Vertex> vertices = new ArrayList<>();
        int[] sources = new int[corners.size()];
        int[] indices = new int[corners.size()];
        for (int i = 0; i < corners.size(); i++) {
            var vertex = corners.get(i);
            int slot = firstSlots.getInt(vertex);
            if (slot < 0) {
                slot = vertices.size();
                firstSlots.put(vertex, slot);
                sources[slot] = i;
                vertices.add(vertex);
            } else if (!sameAttributes(data, sources[slot] * stride, i * stride, stride)) {
                byte[] bytes = new byte[stride];
                data.get(i * stride, bytes);
                var key = new Key(vertex, bytes);
                Integer variant = seamSlots.get(key);
                if (variant == null) {
                    variant = vertices.size();
                    seamSlots.put(key, variant);
                    sources[variant] = i;
                    vertices.add(vertex);
                }
                slot = variant;
            }
            indices[i] = slot;
        }
        return new Result(List.copyOf(vertices), Arrays.copyOf(sources, vertices.size()), indices);
    }

    private static boolean sameAttributes(ByteBuffer data, int first, int second, int stride) {
        int i = 0;
        for (; i <= stride - Long.BYTES; i += Long.BYTES) {
            if (data.getLong(first + i) != data.getLong(second + i)) return false;
        }
        for (; i < stride; i++) {
            if (data.get(first + i) != data.get(second + i)) return false;
        }
        return true;
    }

    private record Key(GltfModelCache.Vertex vertex, byte[] bytes) {
        @Override public int hashCode() { return 31 * System.identityHashCode(vertex) + Arrays.hashCode(bytes); }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && vertex == key.vertex && Arrays.equals(bytes, key.bytes);
        }
    }
}
