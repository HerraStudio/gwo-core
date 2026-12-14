package com.sgr792.gwo.content;

import com.google.gson.JsonObject;

/** A firearm definition loaded exclusively from {@code weapons/firearms}. */
public record FirearmDefinition(GunDefinition runtime) implements WeaponDefinition {
    public FirearmDefinition {
        if (runtime == null || runtime.isMeleeWeapon()) {
            throw new IllegalArgumentException("firearm definition must contain firearm runtime data");
        }
    }

    public static FirearmDefinition fromJson(JsonObject source) {
        JsonObject json = source.deepCopy();
        if (json.has("weapon_type")
                && !"firearm".equalsIgnoreCase(json.get("weapon_type").getAsString())) {
            throw new IllegalArgumentException("weapons/firearms cannot declare a melee weapon");
        }
        json.addProperty("weapon_type", "firearm");
        return new FirearmDefinition(GunDefinition.fromJson(json));
    }
}
