package com.sgr792.gwo.client.model;

import java.nio.FloatBuffer;
import org.joml.Vector3f;

/** Resolves glTF vertex normals consistently for every CPU and GPU render representation. */
public final class MeshNormalResolver {
    private static final float MIN_LENGTH_SQUARED = 1.0E-12F;
    private static final Vector3f DEFAULT_NORMAL = new Vector3f(0.0F, 1.0F, 0.0F);

    private MeshNormalResolver() {}

    public static Vector3f faceNormal(FloatBuffer positions, int first, int second, int third) {
        if (!hasVector(positions, first) || !hasVector(positions, second) || !hasVector(positions, third)) {
            return new Vector3f(DEFAULT_NORMAL);
        }
        Vector3f a = vector(positions, first);
        Vector3f edgeB = vector(positions, second).sub(a);
        Vector3f edgeC = vector(positions, third).sub(a);
        Vector3f face = edgeB.cross(edgeC);
        return usable(face) ? face.normalize() : new Vector3f(DEFAULT_NORMAL);
    }

    public static Vector3f importedOrFace(FloatBuffer normals, int vertexIndex, Vector3f faceNormal) {
        if (hasUsableImportedNormal(normals, vertexIndex)) {
            return vector(normals, vertexIndex).normalize();
        }
        return usable(faceNormal) ? new Vector3f(faceNormal).normalize() : new Vector3f(DEFAULT_NORMAL);
    }

    public static boolean hasUsableImportedNormal(FloatBuffer normals, int vertexIndex) {
        return hasVector(normals, vertexIndex) && usable(vector(normals, vertexIndex));
    }

    private static boolean hasVector(FloatBuffer buffer, int vertexIndex) {
        if (buffer == null || vertexIndex < 0) return false;
        long offset = (long) vertexIndex * 3L;
        return offset + 2L < buffer.limit();
    }

    private static Vector3f vector(FloatBuffer buffer, int vertexIndex) {
        int offset = vertexIndex * 3;
        return new Vector3f(buffer.get(offset), buffer.get(offset + 1), buffer.get(offset + 2));
    }

    private static boolean usable(Vector3f normal) {
        return normal != null
                && Float.isFinite(normal.x) && Float.isFinite(normal.y) && Float.isFinite(normal.z)
                && normal.lengthSquared() > MIN_LENGTH_SQUARED;
    }
}
