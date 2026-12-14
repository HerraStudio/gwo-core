package com.sgr792.gwo.client.render;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.entity.target.TargetBlockEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
public final class TargetBlockRenderer implements BlockEntityRenderer<TargetBlockEntity>{
 public TargetBlockRenderer(BlockEntityRendererProvider.Context context){}
 @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(TargetBlockEntity be){return com.sgr792.gwo.entity.target.TrainingTargetModel.renderBounds(be.position(),be.yaw());}
 @Override public void render(TargetBlockEntity be,float partial,PoseStack poses,MultiBufferSource buffers,int light,int overlay){poses.pushPose();poses.translate(.5,0,.5);com.sgr792.gwo.client.render.entity.TrainingTargetRenderer.renderModel(be.yaw(),be.angle(partial),poses,buffers,light);poses.popPose();}
}
