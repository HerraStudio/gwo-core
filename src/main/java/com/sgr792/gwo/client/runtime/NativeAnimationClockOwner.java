package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.media.RuntimePose;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Weapon-lifetime clocks; deliberately independent of render-frame pose eviction. */
public final class NativeAnimationClockOwner implements AutoCloseable {
    private final RuntimeAnimationChannelHandler channels;
    private Object identity;
    private RuntimePose pose;
    private boolean releasing;

    public NativeAnimationClockOwner(RuntimeAnimationChannelHandler channels) {
        this.channels = Objects.requireNonNull(channels);
    }

    public void bind(Object identity, Supplier<RuntimePose> factory, UnaryOperator<String> resolver) {
        Objects.requireNonNull(identity);
        if (releasing) throw new IllegalStateException("Retry closing native clocks before binding another weapon");
        if (pose != null) {
            if (this.identity == identity) return;
            throw new IllegalStateException("Reset weapon animation before replacing its native clocks");
        }
        RuntimePose created = Objects.requireNonNull(factory.get());
        try {
            channels.bindNativePose(created, resolver);
        } catch (RuntimeException | Error failure) {
            try { created.close(); }
            catch (IOException | RuntimeException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
        this.identity = identity;
        pose = created;
    }

    /** Active and task-suspended sequences must be released before this owner is closed. */
    public RuntimePose pose() {
        if (pose == null || releasing) throw new IllegalStateException("Native weapon clocks are unavailable");
        return pose;
    }

    @Override public void close() {
        if (pose == null) return;
        channels.unbindNativePose();
        releasing = true;
        try { pose.close(); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
        pose = null;
        identity = null;
        releasing = false;
    }
}
