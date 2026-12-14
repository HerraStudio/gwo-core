package com.sgr792.gwo.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Accepted client action-lifecycle report on the server. Observational only.
 * Includes draw/holster/reload/inspect actions that use the action protocol.
 * Never use this event as evidence that a shot, hit or reload transaction succeeded.
 */
public final class WeaponActionEvent extends WeaponEvent {
    public enum Status { STARTED, UPDATED, PAUSED, RESUMED, COMPLETED, CANCELED, UNKNOWN }
    private final String actionId, instanceId, state, phase;
    private final long sequence;
    private final int progress, status;
    public WeaponActionEvent(ServerPlayer p, ItemStack w, String actionId, String instanceId,
                             String state, String phase, long sequence, int progress, int status) {
        super(p, w); this.actionId = actionId; this.instanceId = instanceId; this.state = state;
        this.phase = phase; this.sequence = sequence; this.progress = progress; this.status = status;
    }
    public String getActionId() { return actionId; }
    public String getInstanceId() { return instanceId; }
    public String getState() { return state; }
    public String getPhase() { return phase; }
    public long getSequence() { return sequence; }
    public int getProgress() { return progress; }
    public Status getStatus() {
        return switch (status) {
            case 0 -> Status.STARTED;
            case 1 -> Status.UPDATED;
            case 2 -> Status.PAUSED;
            case 3 -> Status.RESUMED;
            case 4 -> Status.COMPLETED;
            case 5 -> Status.CANCELED;
            default -> Status.UNKNOWN;
        };
    }
    /** Normalized progress in [0, 1]; the underlying report uses [0, 1000]. */
    public float getProgressFraction() { return Math.clamp(progress / 1000.0F, 0.0F, 1.0F); }
}
