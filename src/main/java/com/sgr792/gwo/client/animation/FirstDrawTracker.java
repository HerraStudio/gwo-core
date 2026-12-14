package com.sgr792.gwo.client.animation;

import java.util.HashSet;
import java.util.Set;

/**
 * Client-session record of weapon identities whose authored first draw has actually started.
 * Preview and warmup renderers never touch this tracker.
 */
public final class FirstDrawTracker {
    private final Set<String> playedIdentities = new HashSet<>();

    public boolean shouldPlay(String identityId) {
        String identity = normalize(identityId);
        return !identity.isEmpty() && !playedIdentities.contains(identity);
    }

    public void markPlayed(String identityId) {
        String identity = normalize(identityId);
        if (!identity.isEmpty()) {
            playedIdentities.add(identity);
        }
    }

    public void clear() {
        playedIdentities.clear();
    }

    int size() {
        return playedIdentities.size();
    }

    private static String normalize(String identityId) {
        return identityId == null ? "" : identityId.trim();
    }
}
