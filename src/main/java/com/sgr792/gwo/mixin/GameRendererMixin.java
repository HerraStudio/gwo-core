package com.sgr792.gwo.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.camera.GunCameraSystem;
import com.sgr792.gwo.client.camera.CameraAnimationProjection;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void gwo$captureWorldFov(Camera camera, float partialTick, boolean configured,
                                    CallbackInfoReturnable<Double> callback) {
        if (!configured) return;
        boolean eligible = Minecraft.getInstance().options.getCameraType().isFirstPerson()
                && GunWeaponStatus.INSTANCE.isHoldingGun()
                && !com.sgr792.gwo.client.armor.ClientArmorPlateController.rendering();
        callback.setReturnValue(CameraAnimationProjection.INSTANCE.worldFov(callback.getReturnValue(), eligible));
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;", ordinal = 0))
    private Matrix4f gwo$referenceCameraProjection(Matrix4f projection) {
        return CameraAnimationProjection.INSTANCE.worldProjection(projection);
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;", ordinal = 1))
    private Matrix4f gwo$referenceCameraCulling(Matrix4f projection) {
        return CameraAnimationProjection.INSTANCE.cullingProjection(projection);
    }

    // Both world and hand rendering call bobHurt unconditionally, including its early returns.
    // Apply once after hurt motion and before optional walking bob, independent of that option.
    @Inject(method = "bobHurt", at = @At("RETURN"))
    private void gwo$recoilCamera(PoseStack poseStack, float partialTick, CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.getCameraType().isFirstPerson()) return;
        Player player = minecraft.player;
        if (player == null) return;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ContentWeaponItem) || GunData.contentId(stack) == null) return;
        GunCameraSystem.applyBobbingView(poseStack, WeaponContentRegistry.get(GunData.contentId(stack)));
    }
}
