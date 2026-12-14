package com.sgr792.gwo.network;

import java.util.LinkedHashMap;
import java.util.Map;

/** Normalizes client shot sequences inside the shooter/gun scope that makes them canonical. */
public final class CanonicalFireEventIds {
    private static final int DEFAULT_MAX_SCOPES = 1024;
    private static final long MAX_REQUEST_AHEAD = 1_000_000L;
    private final int maxScopes;
    private final Map<Scope, Long> latestByScope;

    public CanonicalFireEventIds() {
        this(DEFAULT_MAX_SCOPES);
    }

    CanonicalFireEventIds(int maxScopes) {
        this.maxScopes = Math.max(1, maxScopes);
        this.latestByScope = new LinkedHashMap<>(16, 0.75F, true);
    }

    public synchronized long canonicalize(int shooterId, String gunIdentity, long requestedId) {
        return canonicalize(Integer.toString(shooterId), gunIdentity, requestedId);
    }

    public synchronized long canonicalize(String shooterScope, String gunIdentity, long requestedId) {
        if (shooterScope == null || shooterScope.isBlank()
                || gunIdentity == null || gunIdentity.isBlank()) {
            return -1L;
        }
        Scope scope = new Scope(shooterScope, gunIdentity);
        long latest = latestByScope.getOrDefault(scope, 0L);
        long next = safeNext(latest);
        long maxAccepted = latest > Long.MAX_VALUE - MAX_REQUEST_AHEAD
                ? Long.MAX_VALUE : latest + MAX_REQUEST_AHEAD;
        long canonical = requestedId > latest && requestedId <= maxAccepted
                && requestedId < Long.MAX_VALUE ? requestedId : next;
        latestByScope.put(scope, canonical);
        evictOldestScopes();
        return canonical;
    }

    public synchronized void removeShooter(String shooterScope) {
        if (shooterScope == null || shooterScope.isBlank()) return;
        latestByScope.keySet().removeIf(scope -> shooterScope.equals(scope.shooterScope()));
    }

    synchronized int scopeCount() {
        return latestByScope.size();
    }

    public synchronized void clear() {
        latestByScope.clear();
    }

    private static long safeNext(long latest) {
        return latest <= 0L || latest >= Long.MAX_VALUE - 1L ? 1L : latest + 1L;
    }

    private void evictOldestScopes() {
        while (latestByScope.size() > maxScopes) {
            var iterator = latestByScope.keySet().iterator();
            iterator.next();
            iterator.remove();
        }
    }

    private record Scope(String shooterScope, String gunIdentity) {}
}
