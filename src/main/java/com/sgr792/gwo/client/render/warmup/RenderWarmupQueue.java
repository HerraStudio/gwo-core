package com.sgr792.gwo.client.render.warmup;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.Objects;
import java.util.function.LongSupplier;

public final class RenderWarmupQueue {
    private final Map<Priority, Queue<Task>> tasks = new EnumMap<>(Priority.class);
    private final Set<String> scheduledNames = new HashSet<>();
    private final LongSupplier nanoTime;
    private int total;
    private int completed;
    private int failed;
    private String lastTask = "";
    private long lastTaskNanos;
    private boolean started;
    private final List<String> failedTasks = new ArrayList<>();
    private final List<String> failedTaskDetails = new ArrayList<>();

    public RenderWarmupQueue() {
        this(System::nanoTime);
    }

    RenderWarmupQueue(LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime);
        for (Priority priority : Priority.values()) {
            tasks.put(priority, new ArrayDeque<>());
        }
    }

    public void enqueue(String name, WarmupTask task) {
        enqueue(Priority.NORMAL, name, task);
    }

    public void enqueue(Priority priority, String name, WarmupTask task) {
        if (task == null) return;
        String resolvedName = name == null || name.isBlank() ? "unnamed" : name;
        if (!scheduledNames.add(resolvedName)) return;
        Priority resolvedPriority = priority == null ? Priority.NORMAL : priority;
        tasks.get(resolvedPriority).add(new Task(resolvedName, task, resolvedPriority));
        total++;
    }

    public void cancelPrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) return;
        for (Queue<Task> queue : tasks.values()) {
            queue.removeIf(task -> {
                if (!task.name().startsWith(prefix)) return false;
                scheduledNames.remove(task.name());
                return true;
            });
        }
    }

    public void promotePrefix(String prefix, Priority priority) {
        if (prefix == null || prefix.isBlank() || priority == null) return;
        Queue<Task> destination = tasks.get(priority);
        for (Map.Entry<Priority, Queue<Task>> entry : tasks.entrySet()) {
            if (entry.getKey().ordinal() <= priority.ordinal() || entry.getValue().isEmpty()) continue;
            var iterator = entry.getValue().iterator();
            while (iterator.hasNext()) {
                Task task = iterator.next();
                if (!task.name().startsWith(prefix)) continue;
                iterator.remove();
                destination.add(new Task(task.name(), task.task(), priority));
            }
        }
    }

    public void clear() {
        tasks.values().forEach(Queue::clear);
        scheduledNames.clear();
        total = 0;
        completed = 0;
        failed = 0;
        lastTask = "";
        lastTaskNanos = 0L;
        started = false;
        failedTasks.clear();
        failedTaskDetails.clear();
    }

    public void tick(long budgetNanos) {
        if (budgetNanos <= 0L || pending() <= 0) return;
        started = true;
        long spent = 0L;
        while (pending() > 0 && spent < budgetNanos) {
            Task task = poll();
            if (task == null) return;
            long startedAt = nanoTime.getAsLong();
            long declaredNanos = 0L;
            try {
                TaskResult result = task.task().run();
                declaredNanos = result == null ? 0L : Math.max(0L, result.nanos());
                if (result != null && result.retry()) {
                    tasks.get(task.priority()).add(task);
                    break;
                } else {
                    scheduledNames.remove(task.name());
                    completed++;
                }
            } catch (Exception exception) {
                scheduledNames.remove(task.name());
                failed++;
                if (failedTasks.size() < 8) {
                    failedTasks.add(task.name());
                }
                if (failedTaskDetails.size() < 8) {
                    failedTaskDetails.add(task.name() + " -> " + exception.getClass().getSimpleName()
                            + ": " + (exception.getMessage() == null ? "" : exception.getMessage()));
                }
            } finally {
                // Include work surrounding the task's own timer: dependency checks, resource
                // accounting, deferred results and failures all run on this frame's budget.
                long elapsed = Math.max(0L, nanoTime.getAsLong() - startedAt);
                lastTaskNanos = Math.max(declaredNanos, elapsed);
                lastTask = task.name();
                spent = spent > Long.MAX_VALUE - lastTaskNanos ? Long.MAX_VALUE : spent + lastTaskNanos;
            }
        }
    }

    public List<String> debugLines() {
        if (!started && total == 0) {
            return List.of("warmup: idle");
        }
        List<String> lines = new ArrayList<>();
        lines.add(complete() ? "warmup: complete" : "warmup: running");
        lines.add("warmup.tasks: " + completed + "/" + total + " failed=" + failed + " pending=" + pending());
        lines.add("warmup.priority: critical=" + pending(Priority.CRITICAL)
                + " normal=" + pending(Priority.NORMAL)
                + " low=" + pending(Priority.LOW));
        if (!failedTasks.isEmpty()) {
            lines.add("warmup.failed: " + String.join(", ", failedTasks));
            lines.add("warmup.failed.detail: " + String.join("; ", failedTaskDetails));
        }
        if (!lastTask.isBlank()) {
            lines.add(String.format(Locale.ROOT, "warmup.last: %s %.3f ms", lastTask, lastTaskNanos / 1_000_000.0D));
        }
        return lines;
    }

    public int total() {
        return total;
    }

    public int completed() {
        return completed;
    }

    public int failed() {
        return failed;
    }

    public int pending() {
        return tasks.get(Priority.CRITICAL).size() + tasks.get(Priority.NORMAL).size()
                + tasks.get(Priority.LOW).size();
    }

    /** Returns whether any named prerequisite is still queued, including a yielded retry. */
    public boolean pendingAny(Set<String> names) {
        if (names == null || names.isEmpty()) return false;
        return tasks.values().stream()
                .flatMap(Queue::stream)
                .anyMatch(task -> names.contains(task.name()));
    }

    public boolean complete() {
        return total > 0 && pending() == 0;
    }

    private Task poll() {
        for (Priority priority : Priority.values()) {
            Queue<Task> queue = tasks.get(priority);
            if (!queue.isEmpty()) {
                return queue.poll();
            }
        }
        return null;
    }

    private int pending(Priority priority) {
        Queue<Task> queue = tasks.get(priority);
        return queue == null ? 0 : queue.size();
    }

    public enum Priority {
        CRITICAL,
        NORMAL,
        LOW
    }

    @FunctionalInterface
    public interface WarmupTask {
        TaskResult run() throws Exception;
    }

    public record TaskResult(long nanos, boolean retry) {
        public static TaskResult done(long nanos) {
            return new TaskResult(nanos, false);
        }

        public static TaskResult retry(long nanos) {
            return new TaskResult(nanos, true);
        }
    }

    private record Task(String name, WarmupTask task, Priority priority) {}
}
