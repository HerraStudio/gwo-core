package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.FirstPersonShellRenderer;
import com.sgr792.gwo.client.render.fx.LaserModuleRenderer;
import org.joml.Matrix4f;

public final class FirstPersonFxGraphNode {
    public static final FirstPersonFxGraphNode INSTANCE = new FirstPersonFxGraphNode();

    private FirstPersonFxGraphNode() {
    }

    public void capture(GunRenderSession session) {
        if (session == null || session.renderContext() == null) return;
        GunRenderContext context = session.renderContext();
        FirstPersonShellRenderer.captureCurrentMuzzleLight(session.stack(), session.definition(),
                session.poseSampler(), context.poseStack(), session.graphContext());
        FirstPersonShellRenderer.capturePending(session.stack(), session.model(), session.definition(),
                session.animation(), session.poseSampler(), context.poseStack(), session.texture(),
                session.graphContext());
    }

    public void render(GunRenderSession session, Matrix4f firstPersonGunPose) {
        if (session == null || session.renderContext() == null) return;
        GunRenderContext context = session.renderContext();
        context.poseStack().pushPose();
        try {
            FirstPersonShellRenderer.render(context.poseStack(), context.buffers(),
                    context.packedLight(), context.packedOverlay());
        } finally {
            context.poseStack().popPose();
        }
        context.poseStack().pushPose();
        try {
            FirstPersonShellRenderer.renderMuzzleFlash(session.stack(), session.definition(),
                    session.poseSampler(), firstPersonGunPose, context.buffers(),
                    session.graphContext(), context.packedLight());
        } finally {
            context.poseStack().popPose();
        }
        com.sgr792.gwo.client.render.fx.WeaponHeatRenderer.render(context, firstPersonGunPose,
                com.sgr792.gwo.client.render.fx.WeaponHeatEffects.localOwner());
        LaserModuleRenderer.renderFirstPerson(session);
    }
}
