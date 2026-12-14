package com.sgr792.gwo.mixin;

import com.sgr792.gwo.client.thirdperson.ThirdPersonPlayerArmPoseApplier;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void gwo$preparePairedArms(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                       float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo callback) {
        var stack = entity.getMainHandItem();
        if (!(stack.getItem() instanceof ContentWeaponItem) || !GunData.dualWield(stack)) return;
        var model = (PlayerModel<?>) (Object) this;
        // Vanilla applies an extra 18-degree bend to the hand containing the one logical item.
        if (model.leftArmPose == HumanoidModel.ArmPose.ITEM) model.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        if (model.rightArmPose == HumanoidModel.ArmPose.ITEM) model.rightArmPose = HumanoidModel.ArmPose.EMPTY;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void gwo$applyThirdPersonGunArmPose(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                                      float ageInTicks, float netHeadYaw, float headPitch,
                                                      CallbackInfo callbackInfo) {
        ThirdPersonPlayerArmPoseApplier.applyAfterSetup(entity, (PlayerModel<?>) (Object) this,
                netHeadYaw, headPitch);
    }
}
