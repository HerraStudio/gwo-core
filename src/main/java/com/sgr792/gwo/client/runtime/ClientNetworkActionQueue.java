package com.sgr792.gwo.client.runtime;

import java.util.ArrayDeque;

public final class ClientNetworkActionQueue {
    private static final int MAX_PENDING_ACTIONS = 64;
    private static final ArrayDeque<Runnable> PENDING = new ArrayDeque<>();

    private ClientNetworkActionQueue() {
    }

    public static void enqueue(Runnable action) {
        if (action == null) return;
        synchronized (PENDING) {
            if (PENDING.size() >= MAX_PENDING_ACTIONS) {
                PENDING.removeFirst();
            }
            PENDING.addLast(action);
        }
    }

    public static void drain() {
        int actions;
        synchronized (PENDING) {
            actions = PENDING.size();
        }
        for (int i = 0; i < actions; i++) {
            Runnable action;
            synchronized (PENDING) {
                action = PENDING.pollFirst();
            }
            if (action != null) {
                action.run();
            }
        }
    }

    public static void clear() {
        synchronized (PENDING) {
            PENDING.clear();
        }
    }

    public static int pendingCount() {
        synchronized (PENDING) {
            return PENDING.size();
        }
    }
}
