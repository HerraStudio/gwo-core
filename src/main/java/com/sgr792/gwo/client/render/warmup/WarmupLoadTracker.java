package com.sgr792.gwo.client.render.warmup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** Render-thread load state. Waiting for asynchronous work is not a failed attempt. */
public final class WarmupLoadTracker {
    private static final long WAIT_TIMEOUT_NANOS = 30_000_000_000L;
    private static final long MAX_ACTIVE_POLL_GAP_NANOS = 250_000_000L;
    private static final int MAX_FAILURES = 3;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final LongSupplier clock;
    private int pending;
    private int firstPersonOutstanding;
    private int hudOutstanding;

    public int pending() { return pending; }
    public boolean firstPersonReady() { return firstPersonOutstanding == 0; }
    public boolean hudReady() { return hudOutstanding == 0; }

    public WarmupLoadTracker() { this(System::nanoTime); }
    WarmupLoadTracker(LongSupplier clock) { this.clock = clock; }

    public RenderWarmupQueue.WarmupTask track(String name, boolean firstPerson, boolean hud,
                                             RenderWarmupQueue.WarmupTask task) {
        Entry tracked = entries.computeIfAbsent(name, id -> {
            pending++;
            return new Entry(id);
        });
        if (tracked.phase != Phase.READY) {
            if (firstPerson && !tracked.firstPerson) firstPersonOutstanding++;
            if (hud && !tracked.hud) hudOutstanding++;
        }
        tracked.firstPerson |= firstPerson;
        tracked.hud |= hud;
        return () -> run(tracked, task);
    }

    private RenderWarmupQueue.TaskResult run(Entry entry, RenderWarmupQueue.WarmupTask task) {
        long now = clock.getAsLong();
        if (entry.terminal()) return RenderWarmupQueue.TaskResult.done(0);
        if (entry.started) entry.activeWaitNanos += Math.min(MAX_ACTIVE_POLL_GAP_NANOS,
                Math.max(0L, now - entry.lastPollAt));
        else entry.started = true;
        entry.lastPollAt = now;
        if (entry.phase == Phase.RETRY_WAIT && now < entry.retryAt) return RenderWarmupQueue.TaskResult.retry(0);
        entry.phase = Phase.LOADING;
        try {
            RenderWarmupQueue.TaskResult result = task.run();
            if (result != null && result.retry()) {
                if (entry.activeWaitNanos >= WAIT_TIMEOUT_NANOS) {
                    finish(entry, Phase.FAILED);
                    entry.reason = "Timed out waiting for resource readiness (30 s of active polling); retry or reload resources";
                    return RenderWarmupQueue.TaskResult.done(result.nanos());
                }
                return result;
            }
            finish(entry, Phase.READY);
            entry.reason = "";
            entry.retryAt = 0;
            return result == null ? RenderWarmupQueue.TaskResult.done(0) : result;
        } catch (DeferredPreload deferred) {
            if (entry.firstPerson || entry.hud) throw new IllegalStateException("Required resource cannot be deferred", deferred);
            finish(entry, Phase.READY);
            entry.reason = deferred.getMessage();
            return RenderWarmupQueue.TaskResult.done(0);
        } catch (Exception failure) {
            entry.failures++;
            entry.reason = reason(failure);
            if (entry.failures >= MAX_FAILURES || entry.activeWaitNanos >= WAIT_TIMEOUT_NANOS) {
                finish(entry, Phase.FAILED);
                entry.retryAt = 0;
                return RenderWarmupQueue.TaskResult.done(0);
            }
            entry.phase = Phase.RETRY_WAIT;
            entry.retryAt = clock.getAsLong() + entry.failures * 1_000_000_000L;
            return RenderWarmupQueue.TaskResult.retry(0);
        }
    }

    private void finish(Entry entry, Phase phase) {
        if (entry.terminal()) return;
        entry.phase = phase;
        pending--;
        if (phase == Phase.READY) {
            if (entry.firstPerson) firstPersonOutstanding--;
            if (entry.hud) hudOutstanding--;
        }
    }

    private static String reason(Exception failure) {
        Throwable cause = failure;
        var visited = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        while (cause.getCause() != null && visited.add(cause)) cause = cause.getCause();
        String text = cause.getClass().getSimpleName() + ": "
                + (cause.getMessage() == null ? "resource operation failed" : cause.getMessage());
        return text.length() > 300 ? text.substring(0, 300) : text;
    }

    public Snapshot snapshot() {
        boolean failedRequired = false;
        boolean retrying = false;
        boolean started = false;
        List<Failure> failures = new ArrayList<>();
        long now = clock.getAsLong();
        for (Entry entry : entries.values()) {
            failedRequired |= entry.phase == Phase.FAILED && (entry.firstPerson || entry.hud);
            retrying |= entry.phase == Phase.RETRY_WAIT;
            started |= entry.started;
            if (!entry.reason.isBlank()) failures.add(new Failure(entry.name, entry.firstPerson || entry.hud,
                    entry.phase == Phase.FAILED, entry.failures, entry.reason,
                    Math.max(0L, (entry.retryAt - now + 999_999L) / 1_000_000L)));
        }
        Phase phase = failedRequired ? Phase.FAILED : pending == 0
                ? (failures.isEmpty() ? Phase.READY : Phase.DEGRADED)
                : retrying ? Phase.RETRY_WAIT : started ? Phase.LOADING : Phase.WAITING;
        return new Snapshot(phase, firstPersonReady(), hudReady(), entries.size() - pending,
                pending, entries.size(), List.copyOf(failures));
    }

    public enum Phase { WAITING, LOADING, RETRY_WAIT, READY, DEGRADED, FAILED }
    public static final class DeferredPreload extends Exception {
        public DeferredPreload(String reason) { super(reason); }
    }
    public record Failure(String task, boolean required, boolean terminal, int attempts,
                          String reason, long retryInMillis) {}
    public record Snapshot(Phase phase, boolean firstPersonReady, boolean hudReady,
                           int completed, int pending, int total, List<Failure> failures) {}
    private static final class Entry {
        final String name;
        boolean firstPerson;
        boolean hud;
        Phase phase = Phase.WAITING;
        boolean started;
        long lastPollAt;
        long activeWaitNanos;
        long retryAt;
        int failures;
        String reason = "";
        Entry(String name) { this.name = name; }
        boolean terminal() { return phase == Phase.READY || phase == Phase.FAILED; }
    }
}
