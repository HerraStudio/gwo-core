package com.sgr792.gwo.client.render.fx;

/** Pure game-time state: rendering never adds heat; duplicate network events are harmless. */
public final class WeaponHeatState {
    private float heat;
    private double updated;
    private final java.util.ArrayDeque<Long> recentEvents = new java.util.ArrayDeque<>();
    public boolean shot(long event, double now, float gain, float cooling) {
        if (recentEvents.contains(event)) return false;
        heat = sample(now, cooling);
        updated = now;
        heat = Math.min(1F, heat + gain);
        recentEvents.addLast(event);
        if (recentEvents.size() > 64) recentEvents.removeFirst();
        return true;
    }
    public float sample(double now, float cooling) {
        return Math.max(0F, heat - (float)Math.max(0, now - updated) * cooling);
    }
}
