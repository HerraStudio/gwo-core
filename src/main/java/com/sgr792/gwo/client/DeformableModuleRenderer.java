package com.sgr792.gwo.client;

import com.sgr792.gwo.client.render.context.*;
import com.sgr792.gwo.client.render.gpu.GltfCpuTriangleRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Routes attachment meshes by their authored weights; rigid meshes remain buffered. */
public final class DeformableModuleRenderer {
    private DeformableModuleRenderer() {}

    public static Set<String> meshes(GltfModelCache.BakedGltfModel model) {
        return model == null ? Set.of() : com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.deformingMeshes(model);
    }

    public static void render(ModuleRenderInstance instance, GunRenderContext context,
                              ModuleBonePose pose, boolean modifyScreen) {
        if (instance.model().hasNativePose() || meshes(instance.model()).isEmpty()) return;
        com.sgr792.gwo.client.render.gpu.WeightedModuleGpuRenderer.render(instance, context, pose, modifyScreen,
                GunModuleRenderer.weightedVisibility(instance, context, pose, modifyScreen));
    }

    /** entityCutoutNoCull consumes QUADS: duplicate C so no face spans adjacent triangles. */
    static void emitTriangleAsQuad(VertexConsumer consumer, PoseStack.Pose pose,
                                   GltfModelCache.Vertex a, GltfModelCache.Vertex b, GltfModelCache.Vertex c,
                                   int packedLight, int packedOverlay) {
        GltfCpuTriangleRenderer.emit(consumer, pose, a, packedLight, packedOverlay);
        GltfCpuTriangleRenderer.emit(consumer, pose, b, packedLight, packedOverlay);
        GltfCpuTriangleRenderer.emit(consumer, pose, c, packedLight, packedOverlay);
        GltfCpuTriangleRenderer.emit(consumer, pose, c, packedLight, packedOverlay);
    }
    public static GltfModelCache.Vertex skin(GltfModelCache.Vertex vertex, Matrix4f[] matrices) {
        Vector3f position=new Vector3f(), normal=new Vector3f(); float total=0;
        for(int i=0;i<vertex.weights().length;i++) {
            float weight=vertex.weights()[i]; int joint=vertex.joints()[i];
            if(weight<=0 || joint<0 || joint>=matrices.length) continue;
            position.fma(weight, matrices[joint].transformPosition(new Vector3f(vertex.position())));
            Matrix3f normals=matrices[joint].normal(new Matrix3f());
            normal.fma(weight,normals.transform(new Vector3f(vertex.normal()))); total+=weight;
        }
        if(total<=0)return vertex;
        position.div(total); if(normal.lengthSquared()>1e-12F)normal.normalize(); else normal.set(vertex.normal());
        return new GltfModelCache.Vertex(position,vertex.localPosition(),normal,vertex.uv(),vertex.joints(),vertex.weights(),vertex.dominantJoint());
    }
}
