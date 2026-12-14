package com.sgr792.gwo.client.hud;

/** One recent shot; pellets from the same shot add up instead of fighting for the HUD line. */
public final class TargetReadingState {
    private long shot, updated;
    private int target;
    private double damage, distance;
    private double healthLost;
    private boolean present;
    public void accept(long fireEvent, int targetId, double value, double meters, long now) {
        accept(fireEvent, targetId, value, -1, meters, now);
    }
    public void accept(long fireEvent, int targetId, double value, double loss, double meters, long now) {
        if (!Double.isFinite(loss) || (loss < 0 && loss != -1)) return;
        if(!Double.isFinite(value) || !Double.isFinite(meters) || value<0 || meters<0)return;
        boolean accumulate=present && shot==fireEvent && target==targetId && now-updated>=0 && now-updated<1500;
        accumulate &= (loss < 0) == (healthLost < 0);
        healthLost = accumulate && loss >= 0 ? healthLost + loss : loss;
        damage=accumulate?damage+value:value;
        distance=meters;shot=fireEvent;target=targetId;updated=now;present=true;
    }
    public float opacity(long now) {
        if(!present || now<updated || now-updated>=1500)return 0;
        return (float)Math.min(1,(1500-(now-updated))/350.0);
    }
    public double damage(){return damage;}
    public double healthLost() { return healthLost; }
    public double distance(){return distance;}
    public void clear(){present=false;}
}
