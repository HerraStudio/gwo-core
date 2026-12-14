package com.sgr792.gwo.client.render.context;

import java.util.function.BooleanSupplier;

/** Production routing seam for buffered and CPU glTF render consumers. */
public final class GltfRenderDispatch {
    public enum MainRoute { BUFFERED, STRICT_RUNTIME_ONLY, CPU_FALLBACK }

    private GltfRenderDispatch() {}

    public static MainRoute dispatchMain(MainDriver driver) {
        if (driver.renderBuffered()) return MainRoute.BUFFERED;
        if (driver.strictRuntimeOnly()) return MainRoute.STRICT_RUNTIME_ONLY;
        driver.renderCpuFallback();
        return MainRoute.CPU_FALLBACK;
    }

    public static boolean dispatchBuffered(boolean boneModel, boolean rigidBoneRendering, boolean hasSkin,
                                           BooleanSupplier boneRenderer, BooleanSupplier skinRenderer) {
        if (boneModel) return boneRenderer.getAsBoolean();
        if (rigidBoneRendering && hasSkin) return skinRenderer.getAsBoolean();
        return false;
    }

    public interface MainDriver {
        boolean renderBuffered();
        boolean strictRuntimeOnly();
        void renderCpuFallback();
    }
}
