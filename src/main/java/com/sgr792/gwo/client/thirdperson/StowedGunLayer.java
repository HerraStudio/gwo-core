package com.sgr792.gwo.client.thirdperson;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.content.WeaponContentRegistry;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/** Renders the player's offhand gun as a passive weapon attached to the torso. */
public final class StowedGunLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public StowedGunLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack stack = player.getOffhandItem();
        GunDefinition definition = stowedDefinition(player, stack);
        if (definition == null || !visible(player, definition.offhandStowed())) return;

        GunDefinition.OffhandStowedSettings settings = definition.offhandStowed();
        float[] translation = settings.translation();
        float[] rotation = settings.rotation();
        float scale = settings.scale();
        poseStack.pushPose();
        try {
            getParentModel().body.translateAndRotate(poseStack);
            try (var grip = definition.dualWield() ? ThirdPersonDualGrip.stowed(stack, poseStack) : null;
                 var ignored = StowedGunRenderContext.enter()) {
                poseStack.translate(translation[0], translation[1], translation[2]);
                poseStack.mulPose(stowedRotation(rotation));
                poseStack.scale(scale, scale, scale);
                Minecraft.getInstance().getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIXED,
                        false, poseStack, buffers, player.level(), packedLight,
                        OverlayTexture.NO_OVERLAY, player.getId());
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Applies body-space roll last. This keeps rotation.z intuitive: 45 degrees
     * always means a 45-degree diagonal across the player's back, independent of
     * the model-facing correction in rotation.x/rotation.y.
     */
    static Quaternionf stowedRotation(float[] rotation) {
        return new Quaternionf()
                .rotationZ((float) Math.toRadians(rotation[2]))
                .rotateY((float) Math.toRadians(rotation[1]))
                .rotateX((float) Math.toRadians(rotation[0]));
    }

    public static boolean isStowedOffhand(net.minecraft.world.entity.LivingEntity entity,
                                          ItemStack stack) {
        return stowedDefinition(entity, stack) != null;
    }

    /**
     * Returns whether this stack is authored as a stowed offhand weapon without consulting the
     * player's current inventory. ItemInHandRenderer can submit its cached offhand stack for one
     * frame after the swap-hands packet has already moved that gun into the main hand.
     */
    public static boolean hidesFirstPersonOffhand(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !(stack.getItem() instanceof ContentWeaponItem)
                || GunData.contentId(stack) == null) {
            return false;
        }
        GunDefinition definition = WeaponContentRegistry.get(GunData.contentId(stack));
        return definition != null && definition.offhandStowed().enabled();
    }

    static boolean withinRenderDistance(double distanceSquared, float maxRenderDistance) {
        if (maxRenderDistance <= 0.0F) return false;
        double limit = maxRenderDistance;
        return distanceSquared <= limit * limit;
    }

    private static GunDefinition stowedDefinition(net.minecraft.world.entity.LivingEntity entity,
                                                  ItemStack stack) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player)
                || stack == null
                || stack.isEmpty()
                || !ItemStack.matches(stack, entity.getOffhandItem())
                || !(stack.getItem() instanceof ContentWeaponItem)
                || GunData.contentId(stack) == null) {
            return null;
        }
        GunDefinition definition = WeaponContentRegistry.get(GunData.contentId(stack));
        return definition != null && definition.offhandStowed().enabled() ? definition : null;
    }

    private static boolean visible(AbstractClientPlayer player,
                                   GunDefinition.OffhandStowedSettings settings) {
        Minecraft minecraft = Minecraft.getInstance();
        if (player.isSpectator() || player.isInvisible()) return false;
        if (player == minecraft.player && minecraft.options.getCameraType().isFirstPerson()) return false;
        if (IrisCompat.isRenderingShadowPass() && !settings.castShadow()) return false;
        double distanceSquared = minecraft.gameRenderer.getMainCamera().getPosition()
                .distanceToSqr(player.position());
        return withinRenderDistance(distanceSquared, settings.maxRenderDistance());
    }
}
