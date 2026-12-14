package com.sgr792.gwo.client.model.bone;

public record BoneVertex(float x, float y, float z,
                         float u, float v,
                         float normalX, float normalY, float normalZ,
                         int sourceIndex, String meshName) {
}
