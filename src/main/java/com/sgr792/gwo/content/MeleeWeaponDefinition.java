package com.sgr792.gwo.content;

import com.google.gson.JsonObject;

/** An independent melee definition loaded exclusively from {@code weapons/melee}. */
public record MeleeWeaponDefinition(GunDefinition runtime) implements WeaponDefinition {
    public MeleeWeaponDefinition {
        if (runtime == null || !runtime.isMeleeWeapon()) {
            throw new IllegalArgumentException("melee definition must contain melee runtime data");
        }
    }

    public static MeleeWeaponDefinition fromJson(JsonObject source) {
        JsonObject json = source.deepCopy();
        if (json.has("weapon_type")
                && !"melee".equalsIgnoreCase(json.get("weapon_type").getAsString())) {
            throw new IllegalArgumentException("weapons/melee cannot declare a firearm");
        }
        // The directory is authoritative; content authors do not need a redundant discriminator.
        json.addProperty("weapon_type", "melee");
        return new MeleeWeaponDefinition(GunDefinition.fromJson(json));
    }
}
