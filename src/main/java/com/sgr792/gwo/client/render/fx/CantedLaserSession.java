package com.sgr792.gwo.client.render.fx;

/** Keeps the automatic first-person canted laser scoped to one canted-aim session. */
final class CantedLaserSession {
    private String identity = "";
    private boolean canted;
    private boolean temporaryEnabled;

    boolean active(String gunIdentity, boolean firstPerson,
                   boolean persistentEnabled, boolean cantedTarget) {
        if (!firstPerson) return persistentEnabled;
        update(gunIdentity, persistentEnabled, cantedTarget);
        return persistentEnabled || temporaryEnabled;
    }

    boolean nextPersistentState(String gunIdentity, boolean persistentEnabled,
                                boolean cantedTarget) {
        update(gunIdentity, persistentEnabled, cantedTarget);
        boolean visible = persistentEnabled || temporaryEnabled;
        // A manual choice owns the rest of this canted session. In particular, turning off an
        // automatically illuminated laser must not let the canted override recreate it.
        temporaryEnabled = false;
        return !visible;
    }

    private void update(String gunIdentity, boolean persistentEnabled, boolean cantedTarget) {
        String nextIdentity = gunIdentity == null ? "" : gunIdentity;
        if (!identity.equals(nextIdentity)) {
            identity = nextIdentity;
            canted = false;
            temporaryEnabled = false;
        }
        if (!cantedTarget) {
            canted = false;
            temporaryEnabled = false;
            return;
        }
        if (!canted) {
            canted = true;
            temporaryEnabled = !persistentEnabled;
        } else if (persistentEnabled) {
            // Once the user explicitly enables the persistent laser, that setting replaces the
            // entry-only temporary override. A later manual disable therefore remains disabled.
            temporaryEnabled = false;
        }
    }
}
