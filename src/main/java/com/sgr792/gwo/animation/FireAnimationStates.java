package com.sgr792.gwo.animation;

/** Canonical fire-animation state names. */
public final class FireAnimationStates {
    public static final String FIRE_PRE = "fire_pre";
    public static final String FIRE = "fire";
    public static final String FIRE_POST = "fire_post";
    public static final String FIRE_SETTLE = "fire_settle";
    public static final String AIM_FIRE = "fire_ads";
    public static final String AIM_FIRE_SETTLE = "fire_settle_ads";
    public static final String FIRE_LAST = "fire_last";
    public static final String FIRE_LAST_ADS = "fire_last_ads";
    public static final String FIRE_LAST_SETTLE = "fire_last_settle";
    public static final String AIM_FIRE_LAST_SETTLE = "fire_last_settle_ads";
    public static final String CHARGE_FIRE = "charge_fire";
    public static final String CHARGE_FIRE_LAST = "charge_fire_last";

    private FireAnimationStates() {
    }

    public static boolean isFireAction(String state) {
        return FIRE_PRE.equals(state)
                || FIRE.equals(state)
                || FIRE_POST.equals(state)
                || FIRE_SETTLE.equals(state)
                || AIM_FIRE.equals(state)
                || AIM_FIRE_SETTLE.equals(state)
                || FIRE_LAST.equals(state)
                || FIRE_LAST_ADS.equals(state)
                || FIRE_LAST_SETTLE.equals(state)
                || AIM_FIRE_LAST_SETTLE.equals(state)
                || CHARGE_FIRE.equals(state)
                || CHARGE_FIRE_LAST.equals(state)
                || "dry_fire".equals(state)
                || "aim_dry_fire".equals(state);
    }
}
