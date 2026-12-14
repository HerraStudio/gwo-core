package com.sgr792.gwo.client.render.warmup;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Decode off-thread, publish on the render executor, and retire obsolete decoded images. */
final class AsyncTextureReplacement {
    private AsyncTextureReplacement() {}

    static <T> CompletableFuture<Void> afterDecode(T texture, CompletableFuture<?> decoded,
            BooleanSupplier stillCurrent, Consumer<T> publish, Consumer<T> discard, Executor renderExecutor) {
        return decoded.handleAsync((ignored, failure) -> {
            if (failure != null) {
                try { discard.accept(texture); } catch (RuntimeException cleanup) { failure.addSuppressed(cleanup); }
                throw new CompletionException(failure);
            }
            boolean accepted;
            try {
                accepted = stillCurrent.getAsBoolean();
            } catch (RuntimeException | Error error) {
                try { discard.accept(texture); } catch (RuntimeException cleanup) { error.addSuppressed(cleanup); }
                throw error;
            }
            if (!accepted) {
                discard.accept(texture);
                return null;
            }
            try { publish.accept(texture); }
            catch (RuntimeException | Error error) {
                try { discard.accept(texture); } catch (RuntimeException cleanup) { error.addSuppressed(cleanup); }
                throw error;
            }
            return null;
        }, renderExecutor);
    }

    /** A missing-texture alias borrows a singleton; releasing its GL id damages every alias. */
    static <T> void releaseOwned(T current, T owned, T sharedMissing, Runnable release) {
        if (current != null && current == owned && current != sharedMissing) release.run();
    }
}
