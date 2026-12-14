package com.sgr792.gwo.client.camera;

/** Progress-driven ADS envelope with a separate, finite optical-mode transition. */
public final class ScopeFovTransition {
    static final double ENTER_START = 0.50;
    private String key;
    private boolean entering;
    private double startProgress;
    private double startWeight;
    private double weight;
    private double zoom;
    private double zoomFrom;
    private double zoomTarget;
    private double zoomElapsed;
    private long lastNanos;
    private double reloadWeight;
    private double reloadFrom;
    private double reloadElapsed;
    private boolean reloading;
    private static final double RELOAD_ZOOM_RELIEF = 0.30;

    public static boolean reloadReliefActive(boolean reloadActive, float actionProgress) {
        return reloadActive && actionProgress < 0.80F;
    }

    public double updateAim(String nextKey, double baseFov, float magnification,
                            float progress, boolean aiming, boolean directHandoff,
                            float transitionSeconds, long nowNanos) {
        return updateAim(nextKey, baseFov, magnification, progress, aiming,
                directHandoff, transitionSeconds, nowNanos, false);
    }

    public double updateAim(String nextKey, double baseFov, float magnification,
                            float progress, boolean aiming, boolean directHandoff,
                            float transitionSeconds, long nowNanos, boolean reloadActive) {
        double dt = 0;
        double p = Math.clamp(progress, 0.0F, 1.0F);
        double target = Math.max(1.0F, magnification);
        String normalizedKey = nextKey == null ? "" : nextKey;
        if (key == null || !key.equals(normalizedKey)) {
            key = normalizedKey;
            entering = aiming;
            startProgress = aiming && !directHandoff ? ENTER_START : 0;
            startWeight = 0;
            weight = 0;
            zoom = zoomFrom = zoomTarget = target;
            zoomElapsed = 0;
            lastNanos = nowNanos;
            reloadWeight = reloadFrom = reloadElapsed = 0;
            reloading = false;
        } else {
            dt = Math.clamp((nowNanos - lastNanos) / 1_000_000_000.0, 0, 0.05);
            lastNanos = nowNanos;
            if (Double.compare(target, zoomTarget) != 0) {
                zoomFrom = zoom;
                zoomTarget = target;
                zoomElapsed = 0;
            } else {
                zoomElapsed += dt;
            }
            double modeProgress = Math.clamp(zoomElapsed / Math.clamp(transitionSeconds, 0.01F, 2F), 0, 1);
            zoom = zoomFrom + (zoomTarget - zoomFrom) * smooth(modeProgress);
            if (aiming != entering) {
                entering = aiming;
                startWeight = weight;
                startProgress = p;
                // Only a fresh hip-to-ADS entry waits. Interruptions retain their current zoom.
                if (aiming && weight <= 1e-8 && !directHandoff) {
                    startProgress = Math.max(startProgress, ENTER_START);
                }
            }
        }
        if (entering) {
            double t = startProgress >= 1 ? 1 : Math.clamp((p - startProgress) / (1 - startProgress), 0, 1);
            weight = startWeight + (1 - startWeight) * smooth(t);
        } else {
            double t = startProgress <= 0 ? 1 : Math.clamp((startProgress - p) / startProgress, 0, 1);
            // Ease-out has a nonzero initial slope: no delayed release on aim-out.
            weight = startWeight * (1 - t) * (1 - t);
        }
        // This envelope only changes optical zoom, never the authored weapon pose.
        // Reversals start at the currently displayed value, including interrupted reloads.
        boolean nextReloading = reloadActive && aiming;
        if (nextReloading != reloading) {
            reloading = nextReloading;
            reloadFrom = reloadWeight;
            reloadElapsed = 0;
        } else {
            reloadElapsed += dt;
        }
        double reloadT = Math.clamp(reloadElapsed / (reloading ? 0.20 : 0.25), 0, 1);
        reloadWeight = reloadFrom + ((reloading ? 1 : 0) - reloadFrom) * smooth(reloadT);
        double effectiveZoom = 1 + (zoom - 1) * (1 - RELOAD_ZOOM_RELIEF * reloadWeight);
        return MagnifiedFovMath.fovFromWeight(baseFov, effectiveZoom, weight);
    }

    private static double smooth(double t) { return t * t * (3 - 2 * t); }

    public void clear() {
        key = null;
        entering = false;
        startProgress = startWeight = weight = 0;
        zoom = zoomFrom = zoomTarget = 1;
        zoomElapsed = 0;
        lastNanos = 0;
        reloadWeight = reloadFrom = reloadElapsed = 0;
        reloading = false;
    }
}
