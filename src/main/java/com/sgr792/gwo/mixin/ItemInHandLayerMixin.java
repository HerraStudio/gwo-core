package com.sgr792.gwo.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sgr792.gwo.client.thirdperson.StowedGunLayer;
import com.sgr792.gwo.client.thirdperson.ThirdPersonDualGrip;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/ItemInHandLayer;renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void gwo$positionPairedPistols(ItemInHandLayer<?, ?> layer, LivingEntity entity, ItemStack stack,
                                           ItemDisplayContext context, HumanoidArm arm, PoseStack poses,
                                           MultiBufferSource buffers, int light, Operation<Void> original) {
        try (var grip = ThirdPersonDualGrip.capture(entity, stack, arm, (ArmedModel) layer.getParentModel(), poses)) {
            original.call(layer, entity, stack, context, arm, poses, buffers, light);
        }
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void gwo$hideStowedOffhand(LivingEntity entity, ItemStack stack,
                                       ItemDisplayContext displayContext, HumanoidArm arm,
                                       PoseStack poseStack, MultiBufferSource buffers,
                                       int packedLight, CallbackInfo callback) {
        HumanoidArm offhandArm = entity.getMainArm().getOpposite();
        if (arm == offhandArm && StowedGunLayer.isStowedOffhand(entity, stack)) {
            callback.cancel();
        }
    }
}
