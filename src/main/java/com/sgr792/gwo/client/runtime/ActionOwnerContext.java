package com.sgr792.gwo.client.runtime;

/** Render-thread owner context for callbacks, sounds and effects spawned by an action. */
public final class ActionOwnerContext {
    private static final ThreadLocal<ActionOwnerToken> CURRENT = new ThreadLocal<>();

    private ActionOwnerContext() {}

    public static ActionOwnerToken current() {
        return CURRENT.get();
    }

    public static void run(ActionOwnerToken token, Runnable callback) {
        if (callback == null) return;
        ActionOwnerToken previous = CURRENT.get();
        try {
            if (token == null) CURRENT.remove();
            else CURRENT.set(token);
            callback.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }
}
