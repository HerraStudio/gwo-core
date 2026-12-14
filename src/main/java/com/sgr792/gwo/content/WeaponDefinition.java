package com.sgr792.gwo.content;

/**
 * Root content definition for every first-person weapon.
 *
 * <p>The runtime view contains the shared rendering, animation and presentation data. Gameplay
 * systems must branch on the concrete definition type instead of inferring a weapon kind from
 * firearm-only fields.</p>
 */
public sealed interface WeaponDefinition permits FirearmDefinition, MeleeWeaponDefinition {
    GunDefinition runtime();

    default GunDefinition.WeaponType type() {
        return runtime().weaponType();
    }
}
