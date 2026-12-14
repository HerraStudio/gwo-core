package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.render.direct.DirectRendererGuard;
import com.sgr792.gwo.client.render.direct.FirstPersonFrameData;
import com.sgr792.gwo.client.render.fx.LaserModuleRenderer;
import com.sgr792.gwo.client.render.gpu.GwoFirstPersonDirectRenderer;
import com.sgr792.gwo.client.render.scope.ScopeStencilRenderer;
import com.sgr792.gwo.client.render.scope.ThermalSightRenderer;
import java.util.function.Function;
import org.joml.Matrix4f;

/** Owns the ordered first-person direct-render frame lifecycle. */
public final class FirstPersonRenderCoordinator {
    private FirstPersonRenderCoordinator() {}

    public static void render(GunRenderSession session, FirstPersonFrameData frame, Support support) {

        try (DirectRendererGuard.Scope ignored = DirectRendererGuard.begin()) {
            if (frame == null
                    || !session.renderContext().renderObject().directFramePlan().specialsSupported()
                    || !GwoFirstPersonDirectRenderer.available(frame)) {
                return;
            }
            try (var sweep = com.sgr792.gwo.client.render.gpu.EmissionSweep.begin(session.renderContext())) {
                renderDirectFrame(session, frame, support);
            }
        }

    }

    private static void renderDirectFrame(GunRenderSession session, FirstPersonFrameData frame,
                                          Support support) {
        GunRenderContext context = session.renderContext();

        // Light the world before the weapon writes its opaque surfaces. Compositing
        // scene RGB after those surfaces would show the background through the gun.
        com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.renderFirstPerson(session);

        ScopeStencilRenderer.Target target;
         target = support.resolveScopeStencilTarget(context, frame);
        ScopeStencilRenderer.Pass stencil = ScopeStencilRenderer.begin(target, context, false);
        try (GwoFirstPersonDirectRenderer.DirectFrameScope direct =
                     GwoFirstPersonDirectRenderer.beginFrame(frame)) {
            if (direct == null || !direct.renderOpaque()) return;
            // Native direct batches already include rigid and weighted surfaces.
            // Only ordinary author models need the separate Java palette pass.
            if (!context.model().hasNativePose()
                    && com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.hasOpaque(context)) {
                direct.barrier();
                com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.renderOpaque(
                    context, context.renderObject().material(), bone -> {
                        var status = context.statusCache().status(bone);
                        return status != null && !status.visible();
                    });
            }
            support.renderModuleSpecials(session, frame, direct);
            if (com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer.supports(session)) {
                direct.barrier();
                com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer.render(session);
            }
            ThermalSightRenderer.afterOpaqueWeapon();
            if (!direct.renderTransparent()) return;
            direct.barrier();
            // Mixed-bone transparent surfaces must retain per-vertex weights in the direct path too.
            if (!context.model().hasNativePose()) for (GunVisualState.TransparentEntry entry : context.visualState().transparentEntries()) {
                com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer.render(context, entry,
                        bone -> {
                            var status = context.statusCache().status(bone);
                            return status != null && !status.visible();
                        });
            }
            support.renderWeightedModuleTransparents(session, frame, direct);
            if (stencil != null) ScopeStencilRenderer.applyMode(false);
            var opticalNodes = session.moduleRenderPlan().transparentRenderNodes();
            if (!opticalNodes.isEmpty()) {
                Function<String, Matrix4f> rootResolver = support.moduleRootResolver(context);
                for (ModuleRenderNode node : opticalNodes) {
                    support.renderMagnifiedScopeNode(node, session.moduleRenderPlan(), context, rootResolver);
                }
            }
            // Every magnified ocular masks the ordinary beam, not only hybrid sights.
            boolean splitScopeLaser = target != null;

            if (splitScopeLaser && stencil != null) ScopeStencilRenderer.suspend(stencil, context);
            LaserModuleRenderer.suppressOrdinaryFirstPerson(splitScopeLaser);
            try {
                session.firstPersonContext().renderFirstPersonFx();
            } finally {
                LaserModuleRenderer.suppressOrdinaryFirstPerson(false);
            }
            if (splitScopeLaser) {
                if (stencil != null && ScopeStencilRenderer.resume(stencil, context, false)) {
                    session.firstPersonContext().renderFirstPersonLaser();
                    ScopeStencilRenderer.hold(stencil, context, true);
                    session.firstPersonContext().renderFirstPersonScopeLaser();
                } else {
                    session.firstPersonContext().renderFirstPersonLaser();
                }
            }
        } finally {
            com.sgr792.gwo.client.render.fx.FlashlightModuleRenderer.captureHandDepth();
            ScopeStencilRenderer.end(stencil, context);
        }
    }

    public interface Support {
        ScopeStencilRenderer.Target resolveScopeStencilTarget(GunRenderContext context,
                                                              FirstPersonFrameData frame);

        void renderModuleSpecials(GunRenderSession session, FirstPersonFrameData frame,
                                  GwoFirstPersonDirectRenderer.DirectFrameScope direct);

        default void renderWeightedModuleTransparents(GunRenderSession session, FirstPersonFrameData frame,
                                                       GwoFirstPersonDirectRenderer.DirectFrameScope direct) {}

        Function<String, Matrix4f> moduleRootResolver(GunRenderContext context);

        void renderMagnifiedScopeNode(ModuleRenderNode node, ModuleRenderPlan plan,
                                      GunRenderContext context, Function<String, Matrix4f> rootResolver);
    }
}
