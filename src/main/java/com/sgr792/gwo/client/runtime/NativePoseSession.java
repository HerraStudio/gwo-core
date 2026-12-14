package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.media.RuntimePose;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.function.Supplier;

/** One render-generation owner of an opaque pose; no CPU bone fallback. */
public final class NativePoseSession implements AutoCloseable {
    private final RuntimePose pose;
    private boolean closed;

    public NativePoseSession(Supplier<RuntimePose> factory,RuntimePose.Graph initial) {
        RuntimePose created=Objects.requireNonNull(factory.get());
        try {created.configure(initial);}
        catch(IOException|RuntimeException|Error failure) {
            try {created.close();}catch(IOException|RuntimeException cleanup){failure.addSuppressed(cleanup);}
            if(failure instanceof IOException io)throw new UncheckedIOException(io);
            if(failure instanceof RuntimeException runtime)throw runtime;
            throw (Error)failure;
        }
        pose=created;
    }
    public RuntimePose pose() {
        if(closed)throw new IllegalStateException("Native pose session closed");return pose;
    }
    public void update(RuntimePose.Graph graph) {
        try {pose().configure(graph);}catch(IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public void close() {
        if(closed)return;
        try {pose.close();closed=true;}catch(IOException failure){throw new UncheckedIOException(failure);}
    }
}
