package com.sgr792.gwo.client.thirdperson;

/** Marks an item render as a passive body-mounted gun rather than a held or active gun. */
public final class StowedGunRenderContext {
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private StowedGunRenderContext() {
    }

    public static boolean active() {
        return DEPTH.get() > 0;
    }

    public static Scope enter() {
        DEPTH.set(DEPTH.get() + 1);
        return new Scope();
    }

    public static final class Scope implements AutoCloseable {
        private boolean closed;

        private Scope() {
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            int depth = DEPTH.get() - 1;
            if (depth <= 0) {
                DEPTH.remove();
            } else {
                DEPTH.set(depth);
            }
        }
    }
}
