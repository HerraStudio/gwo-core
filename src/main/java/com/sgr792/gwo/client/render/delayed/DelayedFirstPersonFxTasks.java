package com.sgr792.gwo.client.render.delayed;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class DelayedFirstPersonFxTasks {
    private final int maxTasks;
    private final Deque<Task> tasks = new ArrayDeque<>();

    public DelayedFirstPersonFxTasks(int maxTasks) {
        this.maxTasks = Math.max(1, maxTasks);
    }

    public boolean enqueue(Type type) {
        return enqueue(type, null, null);
    }

    public boolean enqueue(Type type, Vec3 direction) {
        return enqueue(type, direction, null);
    }

    public boolean enqueue(Type type, Vec3 direction, ShotFxEvent event) {
        return enqueue(type, direction, event, Stage.NORMAL, 1, null);
    }

    public boolean enqueue(Type type, Vec3 direction, ShotFxEvent event,
                           Stage stage, int lifeFrames, Matrix4f pose) {
        if (type == null) return false;
        if (count(type) >= maxTasks) {
            return false;
        }
        Task task = new Task(type, direction, event, stage, lifeFrames, pose);
        tasks.addLast(task);

        return true;
    }

    public int count(Type type) {
        int count = 0;
        for (Task task : tasks) {
            if (task.type() == type) count++;
        }
        return count;
    }

    public int discard(Type type) {
        if (type == null || tasks.isEmpty()) return 0;
        int discarded = 0;
        int size = tasks.size();
        for (int i = 0; i < size; i++) {
            Task task = tasks.removeFirst();
            if (task.type() == type) {
                discarded++;

            } else {
                tasks.addLast(task);
            }
        }
        return discarded;
    }

    public List<Task> drain(Type type) {
        return drain(type, new ArrayList<>());
    }

    public List<Task> drain(Type type, List<Task> drained) {
        if (drained == null) {
            return drain(type);
        }
        drained.clear();
        if (type == null || tasks.isEmpty()) return drained;
        int size = tasks.size();
        for (int i = 0; i < size; i++) {
            Task task = tasks.removeFirst();
            if (task.type() == type) {
                drained.add(task);
                retainRemainingLifetime(task);
            } else {
                tasks.addLast(task);
            }
        }

        return drained;
    }

    public List<Task> drain(Stage stage, List<Task> drained) {
        if (drained == null) {
            drained = new ArrayList<>();
        } else {
            drained.clear();
        }
        if (stage == null || tasks.isEmpty()) return drained;
        int size = tasks.size();
        for (int i = 0; i < size; i++) {
            Task task = tasks.removeFirst();
            if (task.stage() == stage) {
                drained.add(task);
                retainRemainingLifetime(task);
            } else {
                tasks.addLast(task);
            }
        }

        return drained;
    }

    private void retainRemainingLifetime(Task task) {
        if (task.lifeFrames() > 1) tasks.addLast(task.nextFrame());
    }

    public void clear() {
        tasks.clear();
    }

    public enum Type {
        SHOT,
        TRACER,
        SHELL,
        ANIMATION_SHELL,
        MUZZLE
    }

    public record Task(Type type, Vec3 direction, ShotFxEvent event,
                       Stage stage, int lifeFrames, Matrix4f pose) {
        public Task(Type type, Vec3 direction) {
            this(type, direction, null);
        }

        public Task(Type type, Vec3 direction, ShotFxEvent event) {
            this(type, direction, event, Stage.NORMAL, 1, null);
        }

        public Task {
            stage = stage == null ? Stage.NORMAL : stage;
            lifeFrames = Math.max(1, lifeFrames);
            pose = pose == null ? null : new Matrix4f(pose);
        }

        @Override
        public Matrix4f pose() {
            return pose == null ? null : new Matrix4f(pose);
        }

        public String sourceGunId() {
            return event == null ? "" : event.sourceGunId();
        }

        public long sourceFireEventId() {
            return event == null ? 0L : event.sourceFireEventId();
        }

        private Task nextFrame() {
            return new Task(type, direction, event, stage, lifeFrames - 1, pose);
        }
    }
}
