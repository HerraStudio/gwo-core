package com.sgr792.gwo.client.render.direct;

public final class DirectRendererGuard {
    private static final ThreadLocal<FrameState> ACTIVE_FRAME = new ThreadLocal<>();

    private DirectRendererGuard() {
    }

    public static Scope begin() {
        if (ACTIVE_FRAME.get() != null) {
            throw new IllegalStateException("A first-person renderer frame is already active");
        }
        ACTIVE_FRAME.set(new FrameState());
        return new Scope();
    }

    public static void assertLegacySubmissionAllowed(String source) {
        FrameState state = ACTIVE_FRAME.get();
        if (state == null) return;
        throw new IllegalStateException("DIRECT first-person renderer entered the legacy submission chain: "
                + safeSource(source));
    }

    public static boolean active() {
        return ACTIVE_FRAME.get() != null;
    }

    public static PassScope beginPass() {
        FrameState state = ACTIVE_FRAME.get();
        if (state == null) {
            throw new IllegalStateException("A DIRECT pass requires an active DIRECT frame");
        }
        if (state.passOpen) {
            throw new IllegalStateException("A DIRECT first-person pass is already active");
        }
        state.passOpen = true;
        return new PassScope(state);
    }

    private static String safeSource(String source) {
        return source == null || source.isBlank() ? "unknown" : source;
    }

    private static final class FrameState {
        private boolean passOpen;
    }

    public static final class Scope implements AutoCloseable {
        private boolean closed;

        private Scope() {
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            FrameState state = ACTIVE_FRAME.get();
            if (state != null && state.passOpen) {
                ACTIVE_FRAME.remove();
                throw new IllegalStateException("DIRECT first-person pass was not closed before frame exit");
            }
            ACTIVE_FRAME.remove();
        }
    }

    public static final class PassScope implements AutoCloseable {
        private final FrameState owner;
        private boolean closed;

        private PassScope(FrameState owner) {
            this.owner = owner;
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            FrameState current = ACTIVE_FRAME.get();
            if (current != owner) {
                throw new IllegalStateException("DIRECT pass closed outside its owning frame");
            }
            owner.passOpen = false;
        }
    }
}
