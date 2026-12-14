package com.sgr792.gwo.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sgr792.gwo.entity.target.MovingTargetCart;
import com.sgr792.gwo.entity.target.StrawTargetCart;
import com.sgr792.gwo.entity.target.TrainingTargetModel;
import com.sgr792.gwo.entity.target.TargetCartRailPose;
import com.sgr792.gwo.client.render.QuadVertexBatch;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class MovingTargetRenderer extends EntityRenderer<MovingTargetCart> {
    private static final ModelResourceLocation CHASSIS = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("gwo", "item/target_cart_chassis"));

    private static final ModelResourceLocation HINGE = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("gwo", "item/target_cart_hinge"));
    private static final TrainingTargetModel.Geometry BOARD =
            TrainingTargetModel.loadGeometry("gwo_target_cart_board.geo.json");
    private static final Map<String, QuadVertexBatch> BOARD_QUADS = TrainingTargetRenderer.compile(BOARD.cubes());

    public MovingTargetRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = .48F;
    }

    public static void registerModel(ModelEvent.RegisterAdditional event) {
        event.register(CHASSIS);
        event.register(HINGE);
    }

    @Override
    public ResourceLocation getTextureLocation(MovingTargetCart cart) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @Override
    public void render(MovingTargetCart cart, float yaw, float partial, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        var origin = TargetCartRailPose.renderPosition(cart, partial);
        var track = TargetCartRailPose.sample(cart, origin, yaw);
        var offset = track.contact().subtract(origin);
        poses.pushPose();
        poses.translate(offset.x, offset.y, offset.z);
        poses.mulPose(Axis.YP.rotationDegrees(-track.yaw()));
        poses.mulPose(Axis.ZP.rotationDegrees(track.pitch()));
        drawHardware(CHASSIS, poses, buffers, light);
        poses.popPose();

        if (cart instanceof StrawTargetCart) {
            super.render(cart, yaw, partial, poses, buffers, light);
            return;
        }
        poses.pushPose();
        var mount = track.deck().subtract(origin);
        poses.translate(mount.x, mount.y - MovingTargetCart.DECK, mount.z);
        poses.mulPose(Axis.YP.rotationDegrees(-cart.boardDirection().toYRot()));
        drawHardware(HINGE, poses, buffers, light);
        poses.translate(0, MovingTargetCart.BOARD_OFFSET, 0);
        TrainingTargetRenderer.renderParts(cart.angle(partial), BOARD.pivot(), BOARD_QUADS, poses, buffers, light);
        poses.popPose();
        super.render(cart, yaw, partial, poses, buffers, light);
    }

    private static void drawHardware(ModelResourceLocation model, PoseStack poses, MultiBufferSource buffers, int light) {
        var minecraft = Minecraft.getInstance();
        poses.pushPose();
        poses.translate(-1, MovingTargetCart.DECK, -1);
        poses.scale(2, 2, 2);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(poses.last(),
                buffers.getBuffer(Sheets.solidBlockSheet()), null, minecraft.getModelManager().getModel(model),
                1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        poses.popPose();
    }
}
