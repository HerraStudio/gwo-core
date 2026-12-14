package com.sgr792.gwo.client.thirdperson;

import java.util.UUID;

/** Immutable state key; a null owner is an explicit non-entity preview namespace. */
public record OwnerQualifiedGunKey(UUID ownerId, String gunIdentity) {
    public OwnerQualifiedGunKey {
        gunIdentity = gunIdentity == null ? "" : gunIdentity.trim();
    }

    public static OwnerQualifiedGunKey of(UUID ownerId, String gunIdentity) {
        return new OwnerQualifiedGunKey(ownerId, gunIdentity);
    }

    public static OwnerQualifiedGunKey ownerless(String gunIdentity) {
        return new OwnerQualifiedGunKey(null, gunIdentity);
    }

    public boolean ownerless() { return ownerId == null; }
    public boolean valid() { return !gunIdentity.isBlank(); }
}
