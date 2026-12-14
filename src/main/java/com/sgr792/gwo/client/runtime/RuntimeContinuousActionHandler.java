package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;
import com.sgr792.gwo.runtime.RuntimeActionPhase;

import java.util.HashMap;
import java.util.Map;

/** Publishes ADS and locomotion weights through the same lifecycle contract as finite actions. */
public final class RuntimeContinuousActionHandler {
    private final Map<String, Entry> entries = new HashMap<>();
    private final StateSink stateSink;
    private long instanceSequence;

    public RuntimeContinuousActionHandler() {
        this((action, active, progress) -> {});
    }

    public RuntimeContinuousActionHandler(StateSink stateSink) {
        this.stateSink = stateSink == null ? (action, active, progress) -> {} : stateSink;
    }

    public void update(String actionId, String identityId, String state, String phase,
                       float progress, boolean active) {
        if (actionId == null || actionId.isBlank()) return;
        ActionCatalog action = ActionCatalog.require(actionId);
        if (action.finite()) {
            throw new IllegalArgumentException("Finite action cannot be advanced by the continuous handler: "
                    + actionId);
        }
        String identity = identityId == null ? "" : identityId;
        String key = actionId + "|" + identity;
        var iterator = entries.entrySet().iterator();
        while (iterator.hasNext()) {
            var candidate = iterator.next();
            if (!candidate.getKey().equals(key) && candidate.getValue().actionId.equals(actionId)) {
                Entry stale = candidate.getValue();
                publish(stale, stale.state, "exit", stale.progress,
                        RuntimeGunTaskHandler.LifecycleStatus.COMPLETED);
                iterator.remove();
            }
        }
        Entry previous = entries.get(key);
        int normalized = Math.clamp(Math.round(progress * 1000.0F), 0, 1000);
        if (!active) {
            if (previous != null) {
                publish(previous, state, phase, normalized, RuntimeGunTaskHandler.LifecycleStatus.COMPLETED);
                entries.remove(key);
            }
            stateSink.update(action, false, normalized);
            return;
        }
        stateSink.update(action, true, normalized);
        if (previous == null) {
            long generation = ++instanceSequence;
            Entry created = new Entry(actionId + "@" + generation, identity, actionId, generation);
            entries.put(key, created);
            publish(created, state, phase, normalized, RuntimeGunTaskHandler.LifecycleStatus.STARTED);
            return;
        }
        if (!state.equals(previous.state) || !phase.equals(previous.phase)
                || normalized / 25 != previous.progress / 25) {
            publish(previous, state, phase, normalized, RuntimeGunTaskHandler.LifecycleStatus.UPDATED);
        }
    }

    public void clear() {
        stateSink.update(ActionCatalog.AIM, false, 0);
        stateSink.update(ActionCatalog.SPRINT, false, 0);
        stateSink.update(ActionCatalog.WEAPON_ALT_MODE, false, 0);
        stateSink.update(ActionCatalog.CHARGE, false, 0);
        stateSink.update(ActionCatalog.POSE, false, 0);
        entries.clear();
        instanceSequence = 0L;
    }

    @FunctionalInterface
    public interface StateSink {
        void update(ActionCatalog action, boolean active, int progress);
    }

    private void publish(Entry entry, String state, String phase, int progress,
                         RuntimeGunTaskHandler.LifecycleStatus status) {
        entry.state = state == null ? entry.actionId : state;
        entry.phase = phase == null ? RuntimeActionPhase.ACTION.id() : phase;
        entry.progress = progress;
        RuntimeActionSync.INSTANCE.onLifecycle(new RuntimeGunTaskHandler.LifecycleSnapshot(
                entry.instanceId, entry.identityId, entry.actionId, entry.state, entry.phase, progress,
                entry.generation, status));
    }

    private static final class Entry {
        private final String instanceId;
        private final String identityId;
        private final String actionId;
        private final long generation;
        private String state = "";
        private String phase = "";
        private int progress;

        private Entry(String instanceId, String identityId, String actionId, long generation) {
            this.instanceId = instanceId;
            this.identityId = identityId;
            this.actionId = actionId;
            this.generation = generation;
        }
    }
}
