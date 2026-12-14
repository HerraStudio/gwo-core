package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.render.command.RenderCommand;
import com.sgr792.gwo.client.render.command.RenderCommandPass;
import com.sgr792.gwo.client.render.command.RenderCommandQueue;
import java.util.function.Consumer;

/** Production first-person command capture shared by the renderer and render graph. */
public final class FirstPersonRenderCommandCollector {
    private FirstPersonRenderCommandCollector() {}

    public static void collect(RenderCommandQueue commandQueue,
            FirstPersonGunRenderContext graphContext, PoseFrameView.Lease frameLease,
            boolean includeArms, boolean armsTransparent,
            Consumer<PoseFrameView.Lease> mainOpaque,
            Consumer<PoseFrameView.Lease> modulesOpaque,
            Consumer<PoseFrameView.Lease> armsOpaque,
            Consumer<PoseFrameView.Lease> armsTransparentAction,
            Consumer<PoseFrameView.Lease> mainTransparent,
            Consumer<PoseFrameView.Lease> moduleTransparent,
            Consumer<PoseFrameView.Lease> fx) {
        commandQueue.add(RenderCommand.of(RenderCommandPass.OPAQUE, "main", frameLease, mainOpaque));
        commandQueue.add(RenderCommand.of(RenderCommandPass.OPAQUE, "modules", frameLease, modulesOpaque));
        if (includeArms) {
            if (graphContext == null) {
                commandQueue.add(RenderCommand.of(RenderCommandPass.OPAQUE, "arms", frameLease, armsOpaque));
            } else {
                graphContext.collectArmsCommands(frameLease, armsTransparent, armsOpaque, armsTransparentAction);
            }
        }
        commandQueue.add(RenderCommand.of(RenderCommandPass.TRANSPARENT, "main_transparent", frameLease,
                mainTransparent));
        commandQueue.add(RenderCommand.of(RenderCommandPass.TRANSPARENT, "module_transparent", frameLease,
                moduleTransparent));
        commandQueue.add(RenderCommand.of(RenderCommandPass.FX, "first_person_fx", frameLease, fx));
    }
}
