package com.sgr792.gwo.client.animation;

/** Identity rules for finite actions while the selected hotbar stack is changing. */
public final class GunHandoffTaskIdentityPolicy {
    private GunHandoffTaskIdentityPolicy() {
    }

    public static boolean shouldCancel(String actionId, String expectedIdentity,
                                       String selectedIdentity, String renderLockedIdentity) {
        if (expectedIdentity == null || expectedIdentity.isBlank()) {
            return false;
        }
        // During GWO -> GWO handoff the selected stack changes immediately, while the authored
        // holster must remain owned by the outgoing stack that is still render-locked on screen.
        if ("drop".equals(actionId) && expectedIdentity.equals(renderLockedIdentity)) {
            return false;
        }
        return !expectedIdentity.equals(selectedIdentity);
    }
}
