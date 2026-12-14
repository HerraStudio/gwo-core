package com.sgr792.gwo.client.model.bone;

import java.util.List;
import java.util.function.Consumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Conservative spatial extent, independent of renderable geometry. */
public record ModelBounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
    public ModelBounds {
        if (!Float.isFinite(minX) || !Float.isFinite(minY) || !Float.isFinite(minZ)
                || !Float.isFinite(maxX) || !Float.isFinite(maxY) || !Float.isFinite(maxZ)
                || minX > maxX || minY > maxY || minZ > maxZ)
            throw new IllegalArgumentException("Invalid model bounds");
    }

    public static ModelBounds of(List<BoneVertex> vertices) {
        if (vertices.isEmpty()) return null;
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var vertex : vertices) {
            Vector3f position = new Vector3f(vertex.x(), vertex.y(), vertex.z());
            min.min(position); max.max(position);
        }
        return new ModelBounds(min.x, min.y, min.z, max.x, max.y, max.z);
    }

    public void transformedCorners(Matrix4f transform, Consumer<Vector3f> consumer) {
        for (int i = 0; i < 8; i++) consumer.accept(transform.transformPosition(new Vector3f(
                (i & 1) == 0 ? minX : maxX, (i & 2) == 0 ? minY : maxY, (i & 4) == 0 ? minZ : maxZ)));
    }
}
