package com.sgr792.gwo.client.runtime;

import java.util.Locale;

/** Strongly typed animation event. Unknown values are content errors, never CUSTOM fallbacks. */
public enum WeaponEvent {
    DRAW("raise"),
    DRAW_FIRST("raise_first"),
    DRAW_QUICK("raise_quick"),
    HOLSTER("drop"),
    HOLSTER_QUICK("drop_quick"),
    HOLSTER_CANCEL("drop_cancel"),
    HOLSTER_GROUND("drop_ground"),
    FIRE_PRE("fire_pre"),
    FIRE("fire"),
    FIRE_POST("fire_post"),
    DRY_FIRE("dry_fire"),
    RELOAD("reload"),
    EMPTY_RELOAD("reload_empty"),
    FAST_RELOAD("fast_reload"),
    RELOAD_START("reload_start"),
    RELOAD_LOOP("reload_loop"),
    RELOAD_END("reload_end"),
    RECHAMBER("rechamber"),
    INSPECT("inspect"),
    EMPTY_INSPECT("inspect_empty"),
    SWITCH_FIRE_MODE("switch_fire_mode"),
    WEAPON_ALT_MODE("weapon_alt_mode"),
    AIM("aim"),
    SPRINT("sprint"),
    MELEE("melee"),
    MELEE_HEAVY("melee_heavy"),
    MELEE_SPRINT("melee_sprint"),
    CHARGE("charge"),
    CHARGE_IN("charge_in"),
    CHARGE_HOLD("charge_hold"),
    CHARGE_RELEASE("charge_release"),
    CHARGE_CANCEL("charge_cancel"),
    POSE("pose");

    private final String id;

    WeaponEvent(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static WeaponEvent require(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if ("fire_settle".equals(normalized)) return FIRE_POST;
        for (WeaponEvent event : values()) {
            if (event.id.equals(normalized)) return event;
        }
        throw new IllegalArgumentException("Unknown weapon event '" + value + "'");
    }
}
