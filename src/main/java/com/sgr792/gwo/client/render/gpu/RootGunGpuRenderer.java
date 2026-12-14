package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer;
import com.sgr792.gwo.client.render.context.GunRenderContext;

/** Submits the receiver/root gun through the buffered bone or skin GPU route. */
public final class RootGunGpuRenderer {
    private RootGunGpuRenderer() {}

    public static boolean renderBone(GunRenderContext context,
                                     GltfRenderMaterial material,
                                     BufferedGltfModelRenderer.BoneSegmentVisibility visible) {
        if (context.model().hasNativePose()) {
            try (var ignored = BufferedGltfModelRenderer.drawSource("main")) {
                return BufferedGltfModelRenderer.renderNativePose(context.model(), material,
                        context.statusCache().nativePose(), context.poseStack().last().pose(),
                        context.packedLight(), visible);
            }
        }
        boolean weighted = WeightedGltfMeshRenderer.renderMeshes(context.model(), context, material,
                context.texture(), name -> !SkinnedPlayerArmRenderer.isArmMesh(name) && visible.visible(name, name)
                        && !context.visualState().transparent(name, name), context.poseSampler()::global,
                (bone, mesh) -> !visible.visible(bone, mesh),
                BufferedGltfModelRenderer.renderPass() == com.sgr792.gwo.client.render.GwoRenderPass.MODIFY_SCREEN);
        try (BufferedGltfModelRenderer.DrawSourceScope ignored =
                     BufferedGltfModelRenderer.drawSource("main")) {
            return BufferedGltfModelRenderer.renderBoneModel(
                    context.model(), material, context.poseStack().last().pose(), context.packedLight(),
                    context.statusCache()::status, (bone, mesh) -> !SkinnedPlayerArmRenderer.isArmMesh(mesh) && visible.visible(bone, mesh)
                            && !(weighted && WeightedGltfMeshRenderer.deforms(context.model(), mesh)));
        }
    }

    public static boolean renderSkin(GunRenderContext context,
                                     GltfRenderMaterial material,
                                     GltfModelCache.Skin skin,
                                     BufferedGltfModelRenderer.RuntimeStatusProvider statusProvider,
                                     BufferedGltfModelRenderer.BoneVisibility visible) {
        // The legacy indexed-bone buffer can only express rigid triangles. Let the existing
        // CPU skin fallback preserve weights when no compiled bone mesh is available.
        if (!WeightedGltfMeshRenderer.deformingMeshes(context.model()).isEmpty()) return false;
        try (BufferedGltfModelRenderer.DrawSourceScope ignored =
                     BufferedGltfModelRenderer.drawSource("main")) {
            return BufferedGltfModelRenderer.render(
                    context.model(), material, context.poseStack().last().pose(), context.packedLight(),
                    statusProvider, visible);
        }
    }
}
