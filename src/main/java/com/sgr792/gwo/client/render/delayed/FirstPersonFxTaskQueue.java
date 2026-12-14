package com.sgr792.gwo.client.render.delayed;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

public final class FirstPersonFxTaskQueue {
    private final DelayedFirstPersonFxTasks tasks;
    private final int maxShots;
    private final int maxMuzzle;
    private final int maxShells;
    private final Set<SourceEventKey> queuedShotEvents = new LinkedHashSet<>();
    private final Deque<PendingShotFxEvent> pendingShots = new ArrayDeque<>();

    public FirstPersonFxTaskQueue(int maxShots, int maxMuzzle, int maxShells) {
        this.maxShots = Math.max(1, maxShots);
        this.maxMuzzle = Math.max(1, maxMuzzle);
        this.maxShells = Math.max(1, maxShells);
        this.tasks = new DelayedFirstPersonFxTasks(Math.max(this.maxShots,
                Math.max(this.maxMuzzle, this.maxShells)));
    }

    public boolean requestPendingShot(PendingShotFxEvent event) {
        if (event == null) return false;
        if (pendingShots.size() + tasks.count(DelayedFirstPersonFxTasks.Type.SHOT) >= maxShots) {

            return false;
        }
        SourceEventKey source = new SourceEventKey(event.sourceGunId(), event.sourceFireEventId());
        if (source.deduplicated() && !queuedShotEvents.add(source)) return false;
        discardSupersededAnimationEffects();
        pendingShots.addLast(event);

        trimShotEvents();
        return true;
    }

    public List<PendingShotFxEvent> drainPending(List<PendingShotFxEvent> buffer) {
        List<PendingShotFxEvent> drained = buffer == null ? new ArrayList<>() : buffer;
        drained.clear();
        while (!pendingShots.isEmpty()) drained.add(pendingShots.removeFirst());

        return drained;
    }

    public List<PendingShotFxEvent> drainPendingForGun(String sourceGunId,
                                                       List<PendingShotFxEvent> buffer) {
        List<PendingShotFxEvent> drained = buffer == null ? new ArrayList<>() : buffer;
        drained.clear();
        String safeSource = sourceGunId == null ? "" : sourceGunId;
        int size = pendingShots.size();
        for (int i = 0; i < size; i++) {
            PendingShotFxEvent pending = pendingShots.removeFirst();
            if (safeSource.equals(pending.sourceGunId())) {
                drained.add(pending);
            } else {
                pendingShots.addLast(pending);
            }
        }

        return drained;
    }

    public boolean enqueueResolvedShot(ShotFxEvent event) {
        if (event == null || tasks.count(DelayedFirstPersonFxTasks.Type.SHOT) >= maxShots) {
            return false;
        }
        return request(DelayedFirstPersonFxTasks.Type.SHOT, event.direction(), event, maxShots);
    }

    public boolean requestTracer(Vec3 direction) {
        return request(DelayedFirstPersonFxTasks.Type.TRACER, direction, maxShots);
    }

    public boolean requestMuzzle() {
        return request(DelayedFirstPersonFxTasks.Type.MUZZLE, null, maxMuzzle);
    }

    public boolean requestAnimationShell() {
        return request(DelayedFirstPersonFxTasks.Type.ANIMATION_SHELL, null, maxShells);
    }

    public int count(DelayedFirstPersonFxTasks.Type type) {
        return tasks.count(type);
    }

    public List<DelayedFirstPersonFxTasks.Task> drain(DelayedFirstPersonFxTasks.Type type,
                                                      List<DelayedFirstPersonFxTasks.Task> buffer) {
        return tasks.drain(type, buffer);
    }

    public List<DelayedFirstPersonFxTasks.Task> drain(Stage stage,
                                                      List<DelayedFirstPersonFxTasks.Task> buffer) {
        return tasks.drain(stage, buffer);
    }

    public void clear() {
        tasks.clear();
        pendingShots.clear();

        queuedShotEvents.clear();
    }

    private void discardSupersededAnimationEffects() {
        tasks.discard(DelayedFirstPersonFxTasks.Type.MUZZLE);
        tasks.discard(DelayedFirstPersonFxTasks.Type.ANIMATION_SHELL);
    }

    private boolean request(DelayedFirstPersonFxTasks.Type type, Vec3 direction, int maxTasks) {
        return request(type, direction, null, maxTasks);
    }

    private boolean request(DelayedFirstPersonFxTasks.Type type, Vec3 direction,
                            ShotFxEvent event, int maxTasks) {
        if (tasks.count(type) >= maxTasks) {
            return false;
        }
        return tasks.enqueue(type, direction, event, stageFor(type), lifeFramesFor(type),
                event == null ? null : event.flashPose());
    }

    private static Stage stageFor(DelayedFirstPersonFxTasks.Type type) {
        return switch (type) {
            case SHOT -> Stage.HIGHEST;
            case MUZZLE -> Stage.HIGH;
            case TRACER -> Stage.NORMAL;
            case SHELL, ANIMATION_SHELL -> Stage.LOW;
        };
    }

    private static int lifeFramesFor(DelayedFirstPersonFxTasks.Type type) {
        return switch (type) {
            case MUZZLE -> 2;
            case SHOT, TRACER, SHELL, ANIMATION_SHELL -> 1;
        };
    }

    private void trimShotEvents() {
        while (queuedShotEvents.size() > maxShots) {
            SourceEventKey first = queuedShotEvents.iterator().next();
            queuedShotEvents.remove(first);
        }
    }

    private record SourceEventKey(String gunId, long fireEventId) {
        private boolean deduplicated() {
            return fireEventId != 0L;
        }
    }
}
