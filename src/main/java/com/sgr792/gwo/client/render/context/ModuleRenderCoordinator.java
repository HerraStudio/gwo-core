package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.compat.IrisCompat;
import java.util.function.Function;
import org.joml.Matrix4f;

/** Traverses the compiled module plan in opaque, transparent, and optical order. */
public final class ModuleRenderCoordinator {
    private ModuleRenderCoordinator() {}

    public static void renderOpaque(GunRenderContext context, Support support) {
        if (!context.definition().moduleTree().enabled()) return;
        ModuleRenderPlan plan = ModuleRenderPlanResolver.current(context);
        if (plan.opaqueRenderNodes().isEmpty()) return;
        Function<String, Matrix4f> rootResolver = support.rootResolver(context);
        for (ModuleRenderNode node : plan.opaqueRenderNodes()) {
            support.renderOpaqueNode(node, plan, context, rootResolver);
        }
    }

    public static void renderTransparent(GunRenderContext context, Support support) {
        if (!context.definition().moduleTree().enabled()) return;
        ModuleRenderPlan plan = ModuleRenderPlanResolver.current(context);
        if (plan.transparentRenderNodes().isEmpty()) return;
        Function<String, Matrix4f> rootResolver = support.rootResolver(context);
        for (ModuleRenderNode node : plan.transparentRenderNodes()) {
            support.renderTransparentNode(node, plan, context, rootResolver);
        }
        IrisCompat.flush(context.buffers());
        for (ModuleRenderNode node : plan.transparentRenderNodes()) {
            support.renderMagnifiedScopeNode(node, plan, context, rootResolver);
        }
    }

    public interface Support {
        Function<String, Matrix4f> rootResolver(GunRenderContext context);

        void renderOpaqueNode(ModuleRenderNode node, ModuleRenderPlan plan,
                              GunRenderContext context, Function<String, Matrix4f> rootResolver);

        void renderTransparentNode(ModuleRenderNode node, ModuleRenderPlan plan,
                                   GunRenderContext context, Function<String, Matrix4f> rootResolver);

        void renderMagnifiedScopeNode(ModuleRenderNode node, ModuleRenderPlan plan,
                                      GunRenderContext context, Function<String, Matrix4f> rootResolver);
    }
}
