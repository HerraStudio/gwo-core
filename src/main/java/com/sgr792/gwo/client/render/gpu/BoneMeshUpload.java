package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/** The original bone meshes are triangle lists with a palette slot in UV1. */
public final class BoneMeshUpload {
    private BoneMeshUpload() {}

    public static GpuBuffer upload(GpuDevice device, BufferBuilder builder, int vertices) {
        try (var data = builder.buildOrThrow()) {
            if (vertices <= 0 || vertices % 3 != 0 || data.drawState().vertexCount() != vertices
                    || data.drawState().primitiveTopology() != PrimitiveTopology.TRIANGLES
                    || data.vertexBuffer().remaining() != Math.multiplyExact(vertices, DefaultVertexFormat.ENTITY.getVertexSize()))
                throw new IllegalArgumentException("Invalid GWO entity triangle stream");
            return device.createBuffer(() -> "GWO glTF vertices", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
        }
    }
}
