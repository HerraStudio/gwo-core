package com.sgr792.gwo.client;

import java.util.HashMap;
import java.util.Map;

final class RemoteShotEventGate {
    private final Map<Scope, Long> latestByScope = new HashMap<>();

    boolean accept(int entityId, String identityId, long fireEventId) {
        if (identityId == null || identityId.isBlank() || fireEventId < 0L) return false;
        Scope scope = new Scope(entityId, identityId);
        Long previous = latestByScope.get(scope);
        if (previous != null && fireEventId <= previous) return false;
        latestByScope.put(scope, fireEventId);
        return true;
    }

    void remove(int entityId) {
        latestByScope.keySet().removeIf(scope -> scope.entityId() == entityId);
    }

    void clear() {
        latestByScope.clear();
    }

    private record Scope(int entityId, String identityId) {}
}
