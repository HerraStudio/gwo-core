package com.sgr792.gwo.client.gui;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** Only images actually displayed in the UI enter this screen-local queue. */
final class RefitPreviewResourceManager implements AutoCloseable {
    private final Function<ResourceLocation, CompletableFuture<Void>> loader;
    private final Map<ResourceLocation, CompletableFuture<Void>> images = new LinkedHashMap<>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<ResourceLocation, CompletableFuture<Void>> eldest) {
            return size() > 128;
        }
    };
    private boolean closed;

    RefitPreviewResourceManager() {
        this(id -> Minecraft.getInstance().getTextureManager().preload(id, Util.backgroundExecutor()));
    }

    RefitPreviewResourceManager(Function<ResourceLocation, CompletableFuture<Void>> loader) {
        this.loader = loader;
    }

    boolean imageReady(ResourceLocation id) {
        if (closed || id == null) return false;
        var future = images.computeIfAbsent(id, loader);
        return future.isDone() && !future.isCompletedExceptionally();
    }

    @Override public void close() {
        closed = true;
        images.clear();
    }
}
