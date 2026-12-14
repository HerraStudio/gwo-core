package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.HashMap;
import java.util.Map;

/**
 * Buffers input briefly. Gameplay side effects stay inside the deferred attempt, so
 * an input that is waiting for a cancel window cannot spend ammunition or send a packet early.
 */
public final class RuntimeInputBuffer {
    private static final int MAX_ENTRIES = 12;
    private final Deque<Entry> entries = new ArrayDeque<>();
    private final Map<String, Long> latestGeneration = new HashMap<>();
    private long requestSequence;

    public Outcome request(String actionId, String identityId, Attempt attempt) {
        ActionCatalog action = ActionCatalog.require(normalize(actionId));
        ActionBufferPolicy.Policy policy = ActionBufferPolicy.forAction(action);
        return request(action.id(), identityId, policy.windowMs(), attempt);
    }

    public Outcome request(String actionId, String identityId, long ttlMs, Attempt attempt) {
        if (attempt == null) return Outcome.DROP;
        String action = normalize(actionId);
        String identity = normalize(identityId);
        ActionCatalog catalogAction = ActionCatalog.require(action);
        ActionBufferPolicy.Policy policy = ActionBufferPolicy.forAction(catalogAction);
        if (policy.maxQueued() == 0) return Outcome.DROP;
        String key = key(action, identity);
        long generation = ++requestSequence;
        latestGeneration.put(key, generation);
        Outcome result = attempt.tryRun();
        if (result != Outcome.BLOCKED) {
            entries.removeIf(entry -> entry.actionId().equals(action) && entry.identityId().equals(identity));
            return result;
        }
        entries.removeIf(entry -> entry.actionId().equals(action) && entry.identityId().equals(identity));
        long maxWindowMs = catalogAction.family() == ActionCatalog.Family.MELEE ? 60_000L : 2_000L;
        entries.addLast(new Entry(action, identity, generation,
                System.currentTimeMillis() + Math.clamp(ttlMs, 1L, maxWindowMs), attempt));
        trimAction(action, policy.maxQueued());
        while (entries.size() > MAX_ENTRIES) entries.removeFirst();
        return Outcome.BUFFERED;
    }

    public void tick(String heldIdentityId) {
        long now = System.currentTimeMillis();
        String held = normalize(heldIdentityId);
        Iterator<Entry> iterator = entries.iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (now > entry.expiresAtMs()
                    || entry.generation() != latestGeneration.getOrDefault(
                    key(entry.actionId(), entry.identityId()), -1L)
                    || (!entry.identityId().isBlank()
                    && !entry.identityId().equals(held))) {
                iterator.remove();
                continue;
            }
            Outcome result = entry.attempt().tryRun();
            if (result != Outcome.BLOCKED) iterator.remove();
            if (result == Outcome.EXECUTED) break;
        }
    }

    public void cancel(String actionId, String identityId) {
        String action = normalize(actionId);
        String identity = normalize(identityId);
        entries.removeIf(entry -> (action.isBlank() || entry.actionId().equals(action))
                && (identity.isBlank() || entry.identityId().equals(identity)));
        latestGeneration.entrySet().removeIf(entry -> {
            int separator = entry.getKey().indexOf('\u0000');
            String queuedAction = separator < 0 ? entry.getKey() : entry.getKey().substring(0, separator);
            String queuedIdentity = separator < 0 ? "" : entry.getKey().substring(separator + 1);
            return (action.isBlank() || queuedAction.equals(action))
                    && (identity.isBlank() || queuedIdentity.equals(identity));
        });
    }

    public void clear() {
        entries.clear();
        latestGeneration.clear();
        requestSequence = 0L;
    }

    public int size() {
        return entries.size();
    }

    public boolean hasPendingMelee(String identityId) {
        long now = System.currentTimeMillis();
        String identity = normalize(identityId);
        for (Entry entry : entries) {
            if (entry.identityId().equals(identity) && entry.expiresAtMs() >= now
                    && ActionCatalog.require(entry.actionId()).family() == ActionCatalog.Family.MELEE
                    && entry.generation() == latestGeneration.getOrDefault(key(entry.actionId(), identity), -1L)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static String key(String actionId, String identityId) {
        return actionId + '\u0000' + identityId;
    }

    private void trimAction(String actionId, int maxQueued) {
        int count = 0;
        for (Entry entry : entries) {
            if (entry.actionId().equals(actionId)) count++;
        }
        while (count > maxQueued) {
            Iterator<Entry> iterator = entries.iterator();
            while (iterator.hasNext()) {
                if (iterator.next().actionId().equals(actionId)) {
                    iterator.remove();
                    count--;
                    break;
                }
            }
        }
    }

    @FunctionalInterface
    public interface Attempt {
        Outcome tryRun();
    }

    public enum Outcome {
        EXECUTED,
        BLOCKED,
        BUFFERED,
        DROP
    }

    private record Entry(String actionId, String identityId, long generation,
                         long expiresAtMs, Attempt attempt) {}
}
