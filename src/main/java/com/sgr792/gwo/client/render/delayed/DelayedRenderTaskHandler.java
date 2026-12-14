package com.sgr792.gwo.client.render.delayed;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@OnlyIn(Dist.CLIENT)
public final class DelayedRenderTaskHandler {
    private DelayedRenderTaskHandler() {}

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Stage.HIGHEST.handleTasks(event);
        Stage.HIGH.handleTasks(event);
        Stage.NORMAL.handleTasks(event);
        Stage.LOW.handleTasks(event);
        Stage.LOWEST.handleTasks(event);
    }
}
