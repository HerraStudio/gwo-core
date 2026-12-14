package com.sgr792.gwo.network;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Owns request/response ordering state; payload wire formats are unchanged. */
final class ActionRequestSequences {
    private static final Map<String, Long> SERVER_REQUEST_SEQUENCES = new HashMap<>();
    private static final Map<String, Long> CLIENT_REQUEST_SEQUENCES = new HashMap<>();
    private static final Map<String, Long> CLIENT_RESPONSE_SEQUENCES = new HashMap<>();

    private ActionRequestSequences() {}

    static boolean acceptClientResponse(String action, String identityId, long requestId) {
        if (action == null || action.isBlank() || identityId == null || identityId.isBlank()
                || requestId <= 0L) return false;
        String key = action + "|" + identityId;
        synchronized (CLIENT_REQUEST_SEQUENCES) {
            if (requestId != CLIENT_REQUEST_SEQUENCES.getOrDefault(identityId, 0L)) return false;
        }
        synchronized (CLIENT_RESPONSE_SEQUENCES) {
            long previous = CLIENT_RESPONSE_SEQUENCES.getOrDefault(key, 0L);
            if (requestId <= previous) return false;
            CLIENT_RESPONSE_SEQUENCES.put(key, requestId);
            return true;
        }
    }

    static void markClientRequest(String identityId, long requestId) {
        if (identityId == null || identityId.isBlank() || requestId <= 0L) return;
        synchronized (CLIENT_REQUEST_SEQUENCES) {
            CLIENT_REQUEST_SEQUENCES.merge(identityId, requestId, Math::max);
        }
    }

    static boolean acceptServerRequest(UUID playerId, String action, String identityId, long requestId) {
        if (playerId == null || action == null || action.isBlank() || identityId == null
                || identityId.isBlank() || requestId <= 0L) return false;
        String key = playerId + "|" + action + "|" + identityId;
        synchronized (SERVER_REQUEST_SEQUENCES) {
            long previous = SERVER_REQUEST_SEQUENCES.getOrDefault(key, 0L);
            if (requestId <= previous) return false;
            SERVER_REQUEST_SEQUENCES.put(key, requestId);
            return true;
        }
    }

    static void clearServerRequestSequences() {
        synchronized (SERVER_REQUEST_SEQUENCES) {
            SERVER_REQUEST_SEQUENCES.clear();
        }
    }

    static void clearServerRequestSequences(UUID playerId) {
        if (playerId == null) return;
        String prefix = playerId + "|";
        synchronized (SERVER_REQUEST_SEQUENCES) {
            SERVER_REQUEST_SEQUENCES.keySet().removeIf(key -> key.startsWith(prefix));
        }
    }

    static void clearClientResponseSequences() {
        synchronized (CLIENT_REQUEST_SEQUENCES) {
            CLIENT_REQUEST_SEQUENCES.clear();
        }
        synchronized (CLIENT_RESPONSE_SEQUENCES) {
            CLIENT_RESPONSE_SEQUENCES.clear();
        }
    }

}
