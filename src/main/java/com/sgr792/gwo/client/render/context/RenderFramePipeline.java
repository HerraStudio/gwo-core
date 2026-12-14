package com.sgr792.gwo.client.render.context;
public final class RenderFramePipeline {
    private RenderFramePipeline() {
    }

    public interface Tasks {
        default void beginFrame() {
        }

        default void updateTasks() {
        }

        default void updateAnimation() {
        }

        default void updateRecoil() {
        }

        default void updateCamera() {
        }

        default void updateBoneStatus() {
        }

        default void updateVisibility() {
        }

        default void updateFxMarkers() {
        }

        default void collectRenderCommands() {
        }

        default void renderOpaque() {
        }

        default void renderTransparent() {
        }

        default void renderFx() {
        }

        default void endFrame() {
        }
    }

    public static void execute(Tasks tasks) {
        if (tasks == null) return;
        try {
            tasks.beginFrame();
            tasks.updateTasks();
            tasks.updateAnimation();
            tasks.updateRecoil();
            tasks.updateCamera();
            tasks.updateBoneStatus();
            tasks.updateVisibility();
            tasks.updateFxMarkers();
            tasks.collectRenderCommands();
            tasks.renderOpaque();
            tasks.renderTransparent();
            tasks.renderFx();
        } finally {
            tasks.endFrame();
        }
    }

}
