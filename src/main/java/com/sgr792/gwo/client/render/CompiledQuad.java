package com.sgr792.gwo.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Immutable geometry submitted through the active consumer (including shader wrappers). */
public final class CompiledQuad {
    private final float[] xyzuv;
    private final float nx, ny, nz;
    private final Vector3f normal = new Vector3f();
    public CompiledQuad(float[] xyzuv, float nx, float ny, float nz) {
        if (xyzuv.length != 20) throw new IllegalArgumentException("A quad needs four XYZUV vertices");
        this.xyzuv = xyzuv.clone();
        this.nx = nx; this.ny = ny; this.nz = nz;
    }
    /** NEW_ENTITY layout, matching the ordinary consumer path. Caller owns 144 writable bytes. */
    void writeVertices(PoseStack.Pose pose, long address, int overlay, int light) {
        pose.transformNormal(nx, ny, nz, normal);
        int packedNormal = ((byte)(normal.x * 127) & 255)
                | (((byte)(normal.y * 127) & 255) << 8)
                | (((byte)(normal.z * 127) & 255) << 16);
        var m = pose.pose();
        for (int i = 0; i < 20; i += 5, address += 36) {
            float x = xyzuv[i], y = xyzuv[i + 1], z = xyzuv[i + 2];
            org.lwjgl.system.MemoryUtil.memPutFloat(address, m.m00()*x + m.m10()*y + m.m20()*z + m.m30());
            org.lwjgl.system.MemoryUtil.memPutFloat(address + 4, m.m01()*x + m.m11()*y + m.m21()*z + m.m31());
            org.lwjgl.system.MemoryUtil.memPutFloat(address + 8, m.m02()*x + m.m12()*y + m.m22()*z + m.m32());
            org.lwjgl.system.MemoryUtil.memPutInt(address + 12, -1);
            org.lwjgl.system.MemoryUtil.memPutFloat(address + 16, xyzuv[i + 3]);
            org.lwjgl.system.MemoryUtil.memPutFloat(address + 20, xyzuv[i + 4]);
            org.lwjgl.system.MemoryUtil.memPutInt(address + 24, overlay);
            org.lwjgl.system.MemoryUtil.memPutInt(address + 28, light);
            org.lwjgl.system.MemoryUtil.memPutInt(address + 32, packedNormal);
        }
    }
    public void draw(PoseStack.Pose pose, VertexConsumer consumer, int overlay, int light) {
        pose.transformNormal(nx, ny, nz, normal);
        var m = pose.pose();
        for (int i = 0; i < 20; i += 5) {
            float x = xyzuv[i], y = xyzuv[i + 1], z = xyzuv[i + 2];
            consumer.addVertex(m.m00()*x + m.m10()*y + m.m20()*z + m.m30(),
                    m.m01()*x + m.m11()*y + m.m21()*z + m.m31(),
                    m.m02()*x + m.m12()*y + m.m22()*z + m.m32(),
                    -1, xyzuv[i + 3], xyzuv[i + 4], overlay, light, normal.x, normal.y, normal.z);
        }
    }
}
