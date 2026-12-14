package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.render.context.*;

/** Attachment adapter for the shared weighted-mesh renderer. */
public final class WeightedModuleGpuRenderer {
    private WeightedModuleGpuRenderer() {}
    public static boolean render(ModuleRenderInstance instance, GunRenderContext context,
                                 ModuleBonePose pose, boolean modifyScreen,
                                 BufferedGltfModelRenderer.BoneSegmentVisibility visible) {
        var model = instance.model();
        return WeightedGltfMeshRenderer.renderMeshes(model, context, instance.material(), instance.texture(),
                name -> visible.visible(name, name),
                name -> pose != null ? pose.global(name) : model.nodeInfo(name).globalTransform(),
                (bone, mesh) -> !visible.visible(bone, mesh), modifyScreen);
    }
}
