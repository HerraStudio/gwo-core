package com.sgr792.gwo.client.render.gpu;

import java.nio.FloatBuffer;
import org.joml.Matrix4f;

/** Column-major layout shared by the two bone uniform buffers. */
final class BonePaletteWriter {
    private BonePaletteWriter() {}

    static void putMatrix(FloatBuffer target, Matrix4f matrix) {
        target.put(matrix.m00()).put(matrix.m01()).put(matrix.m02()).put(matrix.m03());
        target.put(matrix.m10()).put(matrix.m11()).put(matrix.m12()).put(matrix.m13());
        target.put(matrix.m20()).put(matrix.m21()).put(matrix.m22()).put(matrix.m23());
        target.put(matrix.m30()).put(matrix.m31()).put(matrix.m32()).put(matrix.m33());
    }
}
