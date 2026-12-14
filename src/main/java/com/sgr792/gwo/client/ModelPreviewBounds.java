package com.sgr792.gwo.client;

import com.sgr792.gwo.client.model.bone.ModelBounds;
import org.joml.Vector3f;

public final class ModelPreviewBounds {
    private ModelPreviewBounds() {}

    public static ModelBounds measure(GltfModelCache.BakedGltfModel model) {
        if (model.nativePreviewBounds() != null) return model.nativePreviewBounds();
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
        var bones = model.boneMeshModel();
        if (bones != null && bones.nativeOnly()) {
            for (var segment : bones.renderableSegments()) {
                if (segment.bounds() == null) throw new IllegalStateException("Missing native preview bounds");
                segment.bounds().transformedCorners(bones.bone(segment.boneId()).bindGlobal(), position -> {
                    min.min(position); max.max(position);
                });
            }
        } else {
            for (var triangle : model.triangles()) {
                for (var vertex : java.util.List.of(triangle.a(), triangle.b(), triangle.c())) {
                    min.min(vertex.position()); max.max(vertex.position());
                }
            }
        }
        return model.isEmpty() ? null : new ModelBounds(min.x, min.y, min.z, max.x, max.y, max.z);
    }
}
