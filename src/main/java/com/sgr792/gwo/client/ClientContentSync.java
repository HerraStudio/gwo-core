package com.sgr792.gwo.client;

import com.sgr792.gwo.content.ContentManifest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Client-thread owner of a single verification challenge. Workers never install registries or send packets. */
final class ClientContentSync {
    private long generation;
    private boolean sent;
    private Object connection;
    private CompletableFuture<ContentManifest.ClientCheck> pending;
    private CompletableFuture<Void> draining = CompletableFuture.completedFuture(null);

    void request(Object connection, long generation) {
        if (pending != null) {
            // Drop the result immediately and serialize scans of shared archive/diagnostic state.
            draining = pending.handle((ignored, failure) -> null);
            pending = null;
        }
        this.connection = generation > 0 ? connection : null;
        this.generation = generation;
        sent = false;
    }

    void reload() {
        request(connection, generation);
    }

    record Reply(long generation, String digest) {}

    boolean requested() {
        return generation > 0 && !sent;
    }

    Reply poll(Object current, boolean integrated, Executor executor) {
        if (!requested() || current == null) return null;
        if (current != connection) {
            request(null, 0);
            return null;
        }
        if (!draining.isDone()) return null;
        String digest;
        try {
            if (pending == null) {
                pending = CompletableFuture.supplyAsync(() -> {
                    try {
                        return ContentManifest.prepareClient(integrated);
                    } catch (IOException error) {
                        throw new UncheckedIOException(error);
                    }
                }, executor);
                return null;
            }
            if (!pending.isDone()) return null;
            var result = pending.getNow(null);
            pending = null;
            digest = result.publishIfCurrent();
            if (digest == null) return null;
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Unable to reload local GWO content", failure);
            digest = "manifest-config-error";
        }
        pending = null;
        sent = true;
        return new Reply(generation, digest);
    }
}
