package com.sgr792.gwo.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import com.sgr792.gwo.entity.target.TrainingDummy;
import com.sgr792.gwo.entity.target.StrawTargetCart;
import com.sgr792.gwo.entity.target.TargetCartRailPose;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

public final class TrainingDummyRenderer extends EntityRenderer<TrainingDummy>
        implements RenderLayerParent<TrainingDummy, HumanoidArmorModel<TrainingDummy>> {
    private final HumanoidArmorModel<TrainingDummy> armorPose;
    private final HumanoidArmorLayer<TrainingDummy, HumanoidArmorModel<TrainingDummy>, HumanoidArmorModel<TrainingDummy>> armor;
    private static final ModelResourceLocation BASE = mountModel("base");
    private static final ModelResourceLocation CART_MOUNT = mountModel("cart_mount");
    private static final ModelResourceLocation BOARD = mountModel("board");

    private static ModelResourceLocation mountModel(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("gwo", "item/training_dummy_" + name));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BASE);
        event.register(CART_MOUNT);
        event.register(BOARD);
    }

    public TrainingDummyRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = .4F;
        armorPose = new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
        armorPose.young = false;
        armorPose.leftArm.zRot = (float)Math.toRadians(-7);
        armorPose.rightArm.zRot = -armorPose.leftArm.zRot;
        // Raise the hip pivots one pixel and fit the boots above the footplate.
        armorPose.leftLeg.y = armorPose.rightLeg.y = 11;
        armorPose.leftLeg.yScale = armorPose.rightLeg.yScale = .92F;
        armor = new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager());
    }

    @Override public HumanoidArmorModel<TrainingDummy> getModel() { return armorPose; }

    public static Vec3 mountedOrigin(StrawTargetCart cart, float tick) {
        var origin = TargetCartRailPose.renderPosition(cart, tick);
        var track = TargetCartRailPose.sample(cart, origin, Mth.lerp(tick, cart.yRotO, cart.getYRot()));
        return track.deck().add(0, StrawTargetCart.TARGET_Y - StrawTargetCart.DECK, 0);
    }

    @Override public void render(TrainingDummy entity, float yaw, float tick, PoseStack pose, MultiBufferSource buffers, int light) {
        float size = entity.getScale();
        pose.pushPose();
        var base = BASE;
        if (entity.getVehicle() instanceof StrawTargetCart cart) {
            var mount = mountedOrigin(cart, tick).subtract(TargetCartRailPose.renderPosition(entity, tick));
            pose.translate(mount.x, mount.y, mount.z);
            base = CART_MOUNT;
        }
        pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        drawHardware(base, size, pose, buffers, light);
        double hinge = TrainingDummy.HINGE_HEIGHT * size;
        double hingeZ = -2.75 / 16 * size;
        pose.translate(0, hinge, hingeZ);
        pose.mulPose(Axis.XP.rotationDegrees((float)entity.foldAngle(tick)));
        pose.translate(0, -hinge, -hingeZ);
        drawHardware(BOARD, size, pose, buffers, light);
        // The straw shoulders sit 25.5 model pixels above the bottom of the base.
        pose.translate(0, 25.5 / 16 * size, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(-size, -size, size);
        armor.render(pose, buffers, light, entity, 0, 0, tick, 0, 0, 0);
        pose.popPose();
    }

    private static void drawHardware(ModelResourceLocation part, float size, PoseStack pose, MultiBufferSource buffers, int light) {
        var client = Minecraft.getInstance();
        pose.pushPose();
        pose.scale(2 * size, 2 * size, 2 * size);
        pose.translate(-.5, 0, -.5);
        var sheet = part.equals(BOARD) ? Sheets.cutoutBlockSheet() : Sheets.solidBlockSheet();
        client.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(sheet),
                null, client.getModelManager().getModel(part), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }

    @Override public ResourceLocation getTextureLocation(TrainingDummy entity) { return InventoryMenu.BLOCK_ATLAS; }
}
