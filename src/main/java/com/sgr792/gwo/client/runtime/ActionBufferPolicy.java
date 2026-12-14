package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;

import java.util.EnumMap;
import java.util.Map;

/** Closed input-buffer policy keyed by the same catalog used by arbitration. */
public final class ActionBufferPolicy {
    private static final Policy NONE = new Policy(1L, 0);
    private static final Map<ActionCatalog, Policy> POLICIES = policies();

    private ActionBufferPolicy() {}

    public static Policy forAction(ActionCatalog action) {
        if (action == null) return NONE;
        return POLICIES.getOrDefault(action, NONE);
    }

    private static Map<ActionCatalog, Policy> policies() {
        EnumMap<ActionCatalog, Policy> values = new EnumMap<>(ActionCatalog.class);
        values.put(ActionCatalog.DRAW, new Policy(350L, 1));
        values.put(ActionCatalog.DRAW_FIRST, new Policy(350L, 1));
        values.put(ActionCatalog.DRAW_QUICK, new Policy(220L, 1));
        values.put(ActionCatalog.HOLSTER, new Policy(350L, 1));
        values.put(ActionCatalog.HOLSTER_QUICK, new Policy(220L, 1));
        values.put(ActionCatalog.HOLSTER_CANCEL, new Policy(180L, 1));
        values.put(ActionCatalog.HOLSTER_GROUND, new Policy(350L, 1));
        values.put(ActionCatalog.FIRE, new Policy(180L, 1));
        values.put(ActionCatalog.DRY_FIRE, new Policy(180L, 1));
        values.put(ActionCatalog.RELOAD, new Policy(420L, 1));
        values.put(ActionCatalog.FAST_RELOAD, new Policy(320L, 1));
        values.put(ActionCatalog.RECHAMBER, new Policy(250L, 1));
        values.put(ActionCatalog.INSPECT, new Policy(250L, 1));
        values.put(ActionCatalog.MELEE, new Policy(220L, 1));
        values.put(ActionCatalog.MELEE_HEAVY, new Policy(260L, 1));
        values.put(ActionCatalog.MELEE_SPRINT, new Policy(220L, 1));
        values.put(ActionCatalog.SWITCH_FIRE_MODE, new Policy(300L, 1));
        values.put(ActionCatalog.WEAPON_ALT_MODE, new Policy(300L, 1));
        values.put(ActionCatalog.CHARGE, new Policy(180L, 1));
        return Map.copyOf(values);
    }

    public record Policy(long windowMs, int maxQueued) {
        public Policy {
            windowMs = Math.clamp(windowMs, 1L, 2_000L);
            maxQueued = Math.clamp(maxQueued, 0, 4);
        }
    }
}
