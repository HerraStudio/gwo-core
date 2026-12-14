package com.sgr792.gwo.mixin;

import com.sgr792.gwo.client.render.gpu.BufferedGltfModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.PipelineManager", remap = false)
public abstract class GwoIrisPipelineMixin {
    @Inject(method = "destroyPipeline", at = @At("HEAD"), require = 0)
    private void gwo$discardProgramBindings(CallbackInfo ci) {
        BufferedGltfModelRenderer.clearShaderBindings();
    }
}
