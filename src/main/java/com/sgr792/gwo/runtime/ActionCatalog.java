package com.sgr792.gwo.runtime;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Closed catalog shared by client animation tasks and server action validation.
 * Animation clip names remain content-authored variants and are deliberately not action ids.
 */
public enum ActionCatalog {
    DRAW("raise", Type.FINITE, Family.EQUIP),
    DRAW_FIRST("raise_first", Type.FINITE, Family.EQUIP),
    DRAW_QUICK("raise_quick", Type.FINITE, Family.EQUIP),
    HOLSTER("drop", Type.FINITE, Family.EQUIP),
    HOLSTER_QUICK("drop_quick", Type.FINITE, Family.EQUIP),
    HOLSTER_CANCEL("drop_cancel", Type.FINITE, Family.EQUIP),
    HOLSTER_GROUND("drop_ground", Type.FINITE, Family.EQUIP),
    FIRE("fire", Type.FINITE, Family.FIRE),
    DRY_FIRE("dry_fire", Type.FINITE, Family.FIRE),
    RELOAD("reload", Type.FINITE, Family.RELOAD),
    FAST_RELOAD("fast_reload", Type.FINITE, Family.RELOAD),
    RECHAMBER("rechamber", Type.FINITE, Family.RECHAMBER),
    INSPECT("inspect", Type.FINITE, Family.INSPECT),
    MELEE("melee", Type.FINITE, Family.MELEE),
    MELEE_HEAVY("melee_heavy", Type.FINITE, Family.MELEE),
    MELEE_SPRINT("melee_sprint", Type.FINITE, Family.MELEE),
    SWITCH_FIRE_MODE("switch_fire_mode", Type.FINITE, Family.MODE),
    WEAPON_ALT_MODE("weapon_alt_mode", Type.CONTINUOUS, Family.MODE),
    CHARGE("charge", Type.CONTINUOUS, Family.CHARGE),
    AIM("aim", Type.CONTINUOUS, Family.POSE),
    SPRINT("sprint", Type.CONTINUOUS, Family.POSE),
    POSE("pose", Type.CONTINUOUS, Family.POSE);

    private static final Map<String, ActionCatalog> BY_ID = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(ActionCatalog::id, Function.identity()));

    private final String id;
    private final Type type;
    private final Family family;

    ActionCatalog(String id, Type type, Family family) {
        this.id = id;
        this.type = type;
        this.family = family;
    }

    public String id() { return id; }
    public Type type() { return type; }
    public Family family() { return family; }
    public boolean finite() { return type != Type.CONTINUOUS; }

    public static ActionCatalog require(String id) {
        ActionCatalog action = BY_ID.get(normalize(id));
        if (action == null) throw new IllegalArgumentException("Unknown weapon action '" + id + "'");
        return action;
    }

    public static ActionCatalog find(String id) {
        return BY_ID.get(normalize(id));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    public enum Type { FINITE, CONTINUOUS, PER_ROUND }
    public enum Family { EQUIP, FIRE, RELOAD, RECHAMBER, INSPECT, MELEE, MODE, CHARGE, POSE }
}
