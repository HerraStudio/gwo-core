package com.sgr792.gwo.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.sgr792.gwo.client.thirdperson.ThirdPersonRenderOwner;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void gwo$captureRenderOwner(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean leftHand, PoseStack poseStack, MultiBufferSource buffers, Level level, int light,
            int overlay, int seed, Operation<Void> original) {
        try (ThirdPersonRenderOwner.Scope ignored =
                     ThirdPersonRenderOwner.pushEntity(entity)) {
            original.call(entity, stack, context, leftHand, poseStack, buffers, level, light, overlay, seed);
        }
    }
}
