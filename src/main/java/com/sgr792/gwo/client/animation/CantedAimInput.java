package com.sgr792.gwo.client.animation;

/**
 * Resolves side-aim input precedence.
 *
 * <p>The right mouse button owns the complete ADS session. A persistent per-weapon selector then
 * chooses either the ordinary optic target or the programmatic tactical-stance target, so a V-key
 * handoff never has to pass through hip fire.</p>
 */
public final class CantedAimInput {
    private CantedAimInput() {
    }

    public static Resolution resolve(boolean supported, boolean tacticalStanceEnabled,
                                     boolean rawOpticAiming,
                                     boolean screenOpen, boolean cantedBlocked, boolean opticBlocked) {
        boolean tacticalSession = supported && tacticalStanceEnabled && rawOpticAiming && !screenOpen;
        boolean canted = tacticalSession && !cantedBlocked;
        boolean optic = rawOpticAiming && !screenOpen && !tacticalSession && !opticBlocked;
        return new Resolution(canted, optic);
    }

    public record Resolution(boolean cantedRequested, boolean opticAiming) {
        public boolean gameplayAiming() {
            return cantedRequested || opticAiming;
        }
    }
}
