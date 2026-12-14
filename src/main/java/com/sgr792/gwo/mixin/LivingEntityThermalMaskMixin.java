package com.sgr792.gwo.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.render.scope.ThermalSightRenderer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityThermalMaskMixin<T extends LivingEntity, M extends EntityModel<T>> {
    // Capture only the body vanilla actually submits, after its animation and pose transforms.
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void gwo$captureHeat(T entity, float yaw, float tick, PoseStack pose, MultiBufferSource buffers,
                                 int light, CallbackInfo ci) {
        if (!ThermalSightRenderer.collecting()) return;
        @SuppressWarnings("unchecked")
        var renderer = (LivingEntityRenderer<T, M>) (Object) this;
        ThermalSightRenderer.captureBody(entity, renderer.getModel(), renderer.getTextureLocation(entity), pose);
    }
}
