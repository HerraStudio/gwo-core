package com.sgr792.gwo.modular.fire;

import com.sgr792.gwo.item.FireMode;
import java.util.EnumMap;
import java.util.Map;

public final class GwoFireModes {
    private static final Map<FireMode, IGwoFireMode> MODES = new EnumMap<>(FireMode.class);

    static {
        register(new SemiFireMode());
        register(new BurstFireMode());
        register(new AutoFireMode());
        register(new ChargeFireMode());
    }

    private GwoFireModes() {
    }

    private static void register(IGwoFireMode mode) {
        MODES.put(mode.mode(), mode);
    }

    public static IGwoFireMode get(FireMode mode) {
        return MODES.getOrDefault(mode, MODES.get(FireMode.SEMI));
    }
}
