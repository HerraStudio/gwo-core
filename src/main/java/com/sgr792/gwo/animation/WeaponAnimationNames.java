package com.sgr792.gwo.animation;

/** Recognizes action names and strips the aim-down-sights suffix to find the hip-fire variant. */
public final class WeaponAnimationNames {
    private WeaponAnimationNames() {}

    public static boolean isAds(String name) {
        return name != null && name.endsWith("_ads");
    }

    public static String hip(String name) {
        if (name == null) return null;
        if (name.endsWith("_ads")) return name.substring(0, name.length() - 4);
        return name;
    }

    public static boolean isReload(String name) {
        String hip = hip(name);
        return hip != null && (hip.equals("reload") || hip.startsWith("reload_"));
    }

    public static boolean isMelee(String name) {
        return name != null && (name.startsWith("melee_") || name.startsWith("gun_butt_"));
    }
}
