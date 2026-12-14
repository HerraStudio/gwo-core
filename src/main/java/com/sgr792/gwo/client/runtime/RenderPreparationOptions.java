package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.config.GwoClientConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Restart-scoped, independent A/B switches; never runs both preparation paths. */
public final class RenderPreparationOptions {
    private RenderPreparationOptions() {}

    public static boolean moduleCache() { return Values.MODULE_CACHE; }
    public static boolean magazineRoot() { return Values.MAGAZINE_ROOT; }
    public static boolean animationCache() { return Values.ANIMATION_CACHE; }

    private static boolean read(ModConfigSpec.BooleanValue option) {
        return GwoClientConfig.SPEC.isLoaded() ? option.get() : option.getDefault();
    }

    private static final class Values {
        static final boolean MODULE_CACHE = read(GwoClientConfig.PREPARE_MODULE_CACHE);
        static final boolean MAGAZINE_ROOT = read(GwoClientConfig.PREPARE_MAGAZINE_ROOT);
        static final boolean ANIMATION_CACHE = read(GwoClientConfig.PREPARE_ANIMATION_CACHE);
    }
}
