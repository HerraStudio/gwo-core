package com.sgr792.gwo.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.render.scope.ThermalSightRenderer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityThermalMaskMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
    @Unique private static final ContextKey<Boolean> GWO_HEAT = new ContextKey<>(Identifier.fromNamespaceAndPath("gwo", "heat"));

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void gwo$heatState(T entity, S state, float partial, CallbackInfo ci) {
        state.setRenderData(GWO_HEAT, entity.isAlive() && !entity.isInvisible() && !entity.isSpectator()
                && !(entity instanceof ArmorStand) && entity != net.minecraft.client.Minecraft.getInstance().getCameraEntity());
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getWhiteOverlayProgress(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)F"))
    private void gwo$captureHeat(S state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (!ThermalSightRenderer.collecting() || !Boolean.TRUE.equals(state.getRenderData(GWO_HEAT))) return;
        @SuppressWarnings("unchecked")
        var renderer = (LivingEntityRenderer<T, S, M>) (Object) this;
        ThermalSightRenderer.captureBody(state, renderer.getModel(), renderer.getTextureLocation(state), pose);
    }
}
