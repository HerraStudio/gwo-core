package com.sgr792.gwo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.GroundWeaponPlacement;
import com.sgr792.gwo.item.ContentWeaponItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void gwo$groundClearance(ItemEntity entity, float yaw, float partialTick, PoseStack poses,
                                    MultiBufferSource buffers, int light, Operation<Void> original) {
        if (!(entity.getItem().getItem() instanceof ContentWeaponItem)) {
            original.call(entity, yaw, partialTick, poses, buffers, light);
            return;
        }
        float bob = IClientItemExtensions.of(entity.getItem()).shouldBobAsEntity(entity.getItem())
                ? Mth.sin((entity.getAge() + partialTick) / 10.0F + entity.bobOffs) * 0.1F + 0.1F : 0.0F;
        try (GroundWeaponPlacement.Scope ignored = GroundWeaponPlacement.push(poses, bob)) {
            original.call(entity, yaw, partialTick, poses, buffers, light);
        }
    }
}
