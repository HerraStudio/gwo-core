package com.sgr792.gwo.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.config.GwoClientConfig;
import com.sgr792.gwo.entity.projectile.BulletEntity;
import com.sgr792.gwo.client.render.fx.FxBudget;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public final class BulletRenderer extends EntityRenderer<BulletEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            GwoMod.MOD_ID, "textures/entity/basic_bullet.png");

    public BulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull BulletEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(@NotNull BulletEntity entity, float entityYaw, float partialTick,
                       @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffers, int packedLight) {
        FirstPersonTracerSnapshotManager.claim(entity);
        if (IrisCompat.isRenderingShadowPass()) return;
        Minecraft minecraft = Minecraft.getInstance();
        boolean firstPerson = minecraft.options.getCameraType() == CameraType.FIRST_PERSON;
        boolean localFirstPerson = firstPerson && minecraft.player != null
                && minecraft.player.getId() == entity.getShooterId();
        if (!localFirstPerson) {
            ThirdPersonTracerPoseManager.claim(entity);
        }
        Vector3f cameraRelative = poseStack.last().pose().getTranslation(new Vector3f());
        float cameraDistance = cameraRelative.length();
        boolean renderProjectile = ProjectileModelRenderer.hasRenderableModel(entity)
                && ProjectileModelRenderer.shouldRender(firstPerson && !entity.isEmbedded(), cameraDistance);
        Vec3 shotOrigin = entity.getFirstPersonShotOrigin();
        Vec3 muzzleOffset = entity.getFirstPersonRenderOffset();
        Vec3 firstPersonGunDirection = entity.getFirstPersonGunDirection();
        Vec3 thirdPersonMuzzle = entity.getThirdPersonMuzzleOrigin();
        Vec3 thirdPersonDirection = entity.getThirdPersonGunDirection();
        Vec3 cameraWorld = minecraft.gameRenderer.getMainCamera().getPosition();
        Vec3 ballisticWorld = cameraWorld.add(
                cameraRelative.x(), cameraRelative.y(), cameraRelative.z());
        Vec3 visualOrigin = localFirstPerson ? shotOrigin : thirdPersonMuzzle;
        double traveledDistance = TracerRenderHelper.traveledDistance(
                ballisticWorld, visualOrigin);
        boolean firstPersonTracerEnabled = !localFirstPerson
                || GwoClientConfig.FIRST_PERSON_BULLET_TRACER.get();
        boolean renderTracer = entity.isTracerVisible() && firstPersonTracerEnabled
                && (!localFirstPerson || shotOrigin != null && muzzleOffset != null)
                && (localFirstPerson || thirdPersonMuzzle != null && thirdPersonDirection != null)
                && TracerRenderHelper.tracerVisible(entity.tickCount, traveledDistance);
        if (!renderProjectile && !renderTracer) return;
        Vector3f velocity = entity.renderDirection().toVector3f();
        if (velocity.lengthSquared() < 1.0E-6F) return;
        float yaw = (float) (Mth.atan2(velocity.x, velocity.z) * (180.0F / Math.PI));
        float horizontal = (float) Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        float pitch = (float) (Mth.atan2(velocity.y, horizontal) * (180.0F / Math.PI));
        if (renderProjectile) {
            poseStack.pushPose();
            TracerRenderHelper.applyTracerRotation(poseStack, yaw, pitch);
            ProjectileModelRenderer.render(entity, firstPerson && !entity.isEmbedded(), cameraDistance, poseStack, buffers, packedLight);
            poseStack.popPose();
        }
        if (renderTracer) {
            double cameraDistanceSquared = cameraDistance * cameraDistance;
            FxBudget.Priority priority = FxBudget.priority(localFirstPerson, cameraDistanceSquared);
            if (!FxBudget.allow(FxBudget.Kind.TRACER, priority,
                    cameraDistanceSquared, true)) {
                renderTracer = false;
            }
        }
        if (renderTracer) {
                double visibleLength = TracerRenderHelper.visibleTrailLength(
                        entity.getDeltaMovement().length(), traveledDistance,
                        entity.getTracerLengthMultiplier());
                TracerRenderHelper.TracerSegment segment = localFirstPerson
                        ? TracerRenderHelper.firstPersonSegment(
                        ballisticWorld, entity.getDeltaMovement(), shotOrigin, muzzleOffset,
                        firstPersonGunDirection,
                        visibleLength)
                        : TracerRenderHelper.thirdPersonGunSegment(
                        thirdPersonMuzzle, thirdPersonDirection, traveledDistance, visibleLength);
                if (segment == null || segment.length() <= 1.0E-6D) {
                    super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
                    return;
                }
                double segmentX = segment.head().x - segment.tail().x;
                double segmentY = segment.head().y - segment.tail().y;
                double segmentZ = segment.head().z - segment.tail().z;
                float segmentYaw = (float) (Mth.atan2(
                        segmentX, segmentZ) * (180.0F / Math.PI));
                float segmentHorizontal = (float) Math.sqrt(
                        segmentX * segmentX + segmentZ * segmentZ);
                float segmentPitch = (float) (Mth.atan2(
                        segmentY, segmentHorizontal) * (180.0F / Math.PI));
                poseStack.pushPose();
                poseStack.translate(segment.head().x - ballisticWorld.x,
                        segment.head().y - ballisticWorld.y,
                        segment.head().z - ballisticWorld.z);
                TracerRenderHelper.applyTracerRotation(poseStack, segmentYaw, segmentPitch);
                VertexConsumer consumer = buffers.getBuffer(TracerRenderHelper.tracerRenderType());
                TracerRenderHelper.renderTracerModelWithLength(
                        poseStack, consumer, segment.length(), cameraDistance,
                        entity.getTracerSizeMultiplier(), entity.getTracerColor());
                SniperSmokeRibbon.markTracerRendered(entity.getShooterId(), entity.getFireEventId());
                poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

}
