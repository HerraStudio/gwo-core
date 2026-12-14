package com.sgr792.gwo.client.runtime;

import java.util.Objects;

/**
 * Converts client lifecycle edges into one-shot runtime reset reasons.
 * The gate deliberately owns no Minecraft objects, so the transition rules stay deterministic and testable.
 */
public final class RuntimeResetGate {
    private boolean playerPresent;
    private boolean playerDead;
    private String weaponIdentity = "";

    public ResetReason observe(boolean hasPlayer, boolean dead, String currentWeaponIdentity) {
        String identity = normalizeIdentity(currentWeaponIdentity);
        if (!hasPlayer) {
            if (!playerPresent) {
                return null;
            }
            clear();
            return ResetReason.WORLD_LEAVE;
        }

        if (!playerPresent) {
            playerPresent = true;
            playerDead = dead;
            weaponIdentity = identity;
            return ResetReason.WORLD_JOIN;
        }

        if (dead && !playerDead) {
            playerDead = true;
            weaponIdentity = identity;
            return ResetReason.PLAYER_DIED;
        }
        playerDead = dead;

        if (!Objects.equals(weaponIdentity, identity)) {
            weaponIdentity = identity;
            return ResetReason.WEAPON_CHANGED;
        }
        return null;
    }

    public void clear() {
        playerPresent = false;
        playerDead = false;
        weaponIdentity = "";
    }

    private static String normalizeIdentity(String identity) {
        return identity == null ? "" : identity;
    }
}
