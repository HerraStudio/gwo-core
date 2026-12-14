package com.sgr792.gwo.network;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Common-side dispatch boundary. The client installs typed callbacks during client registration;
 * registering network codecs on a dedicated server never loads a rendering or client class.
 */
public final class ClientPayloadDispatcher {
    private static final BiConsumer<Class<?>, Throwable> LOG_FAILURE = (type, failure) ->
            LogUtils.getLogger().error("Unable to process GWO client payload {}", type.getName(), failure);
    private static volatile ClientPayloadDispatcher installed = builder().build();

    private final Map<Class<?>, Consumer<CustomPacketPayload>> handlers;
    private final BiConsumer<Class<?>, Throwable> failureReporter;

    private ClientPayloadDispatcher(Map<Class<?>, Consumer<CustomPacketPayload>> handlers,
                                    BiConsumer<Class<?>, Throwable> failureReporter) {
        this.handlers = Map.copyOf(handlers);
        this.failureReporter = failureReporter;
    }

    public static Builder builder() {
        return new Builder(LOG_FAILURE);
    }

    static Builder builder(BiConsumer<Class<?>, Throwable> failureReporter) {
        return new Builder(failureReporter);
    }

    public static void install(ClientPayloadDispatcher dispatcher) {
        installed = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    public static void enqueue(CustomPacketPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> installed.dispatch(payload));
    }

    public Set<Class<?>> registeredTypes() {
        return handlers.keySet();
    }

    public void dispatch(CustomPacketPayload payload) {
        Objects.requireNonNull(payload, "payload");
        Class<?> type = payload.getClass();
        try {
            Consumer<CustomPacketPayload> handler = handlers.get(type);
            if (handler == null) {
                throw new IllegalStateException("No client handler registered for " + type.getName());
            }
            handler.accept(payload);
        } catch (RuntimeException | LinkageError failure) {
            failureReporter.accept(type, failure);
            // Preserve the cause for NeoForge's enqueueWork failure handling; never report success.
            throw failure;
        }
    }

    public static final class Builder {
        private final Map<Class<?>, Consumer<CustomPacketPayload>> handlers = new HashMap<>();
        private final BiConsumer<Class<?>, Throwable> failureReporter;

        private Builder(BiConsumer<Class<?>, Throwable> failureReporter) {
            this.failureReporter = Objects.requireNonNull(failureReporter, "failureReporter");
        }

        public <P extends CustomPacketPayload> Builder bind(Class<P> type, Consumer<? super P> handler) {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(handler, "handler");
            if (handlers.putIfAbsent(type, payload -> handler.accept(type.cast(payload))) != null) {
                throw new IllegalArgumentException("Duplicate client handler for " + type.getName());
            }
            return this;
        }

        public ClientPayloadDispatcher build() {
            return new ClientPayloadDispatcher(handlers, failureReporter);
        }
    }
}
