package com.sgr792.gwo.client.render.fx.muzzleSmoke;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

public final class MuzzleSmokeRenderer {
    private static final ByteBufferBuilder COMPATIBILITY_BUFFER = new ByteBufferBuilder(1024);
    public static final MuzzleSmokeRenderer INSTANCE = new MuzzleSmokeRenderer();

    private MuzzleSmokeRenderer() {
    }

    public void renderOrPushEffect(FastMuzzleSmoke effect, PoseStack.Pose pose, long lastShoot, int light) {
        renderOrPushEffect(effect, pose, lastShoot, light, 1.0F);
    }

    public void renderOrPushEffect(FastMuzzleSmoke effect, PoseStack.Pose pose, long lastShoot, int light,
                                   float alphaMultiplier) {
        if (effect == null) return;
        MultiBufferSource.BufferSource bufferSource = MultiBufferSource.immediate(COMPATIBILITY_BUFFER);
        renderEffect(effect, pose, bufferSource, lastShoot, light, alphaMultiplier);
        bufferSource.endBatch();
    }

    public void renderEffect(FastMuzzleSmoke effect, PoseStack.Pose pose,
                             MultiBufferSource buffers, long shotTime, int light, float alphaMultiplier) {
        if (effect == null || pose == null || buffers == null) return;
        // The caller's FlashTask already owns this shot and its lifetime. A second queue would
        // enqueue old shots again and render the entire smoke list once per active flash.
        PoseStack.Pose renderPose = pose.copy();
        renderPose.pose().translate(0.0F, 0.0F, -0.0125F);
        int seed = Math.floorMod(Long.hashCode(shotTime), 1000);
        effect.render(shotTime, renderPose, buffers, seed, light, alphaMultiplier);
    }

    public void clear() {
        // No retained smoke here; FirstPersonMuzzleFlashRenderer clears the owning shot tasks.
    }

}
