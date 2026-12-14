package com.sgr792.gwo.mixin;

import com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional Iris bridge: capture only after its buffered vanilla hands are flushed. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pathways.HandRenderer", remap = false)
public abstract class GwoIrisFlashlightHandMixin {
    @Inject(method = {"renderSolid", "renderTranslucent"}, at = @At("HEAD"), require = 0)
    private void gwo$beforeFlashlightHands(CallbackInfo ci) {
        FlashlightModuleRenderer.beforeIrisHands();
    }
    @Inject(method = {"renderSolid", "renderTranslucent"}, at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/batchedentityrendering/impl/FullyBufferedMultiBufferSource;endBatch()V",
            shift = At.Shift.AFTER, remap = false), require = 0)
    private void gwo$afterFlashlightHands(CallbackInfo ci) {
        FlashlightModuleRenderer.captureHandDepth();
    }
}
