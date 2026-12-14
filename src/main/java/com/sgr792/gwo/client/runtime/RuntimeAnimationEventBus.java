package com.sgr792.gwo.client.runtime;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

public final class RuntimeAnimationEventBus {
    private final Map<WeaponEvent, List<Listener>> listeners = new EnumMap<>(WeaponEvent.class);

    public void register(WeaponEvent event, int priority, Callback callback) {
        if (event == null || callback == null) return;
        listeners.computeIfAbsent(event, ignored -> new ArrayList<>())
                .add(new Listener(priority, callback));
        listeners.get(event).sort(Comparator.comparingInt(Listener::priority).reversed());
    }

    public void dispatch(WeaponEvent event, EventContext context) {
        List<Listener> eventListeners = listeners.get(event);
        if (eventListeners == null || eventListeners.isEmpty()) return;
        for (Listener listener : eventListeners) {
            listener.callback().trigger(context);
            if (context.canceled()) break;
        }
    }

    public void clear() {
        listeners.clear();
    }

    @FunctionalInterface
    public interface Callback {
        void trigger(EventContext context);
    }

    public static final class EventContext {
        private final String stateName;
        private final Map<String, String> params;
        private final ItemStack stack;
        private boolean canceled;

        public EventContext(String stateName, Map<String, String> params) {
            this(stateName, params, ItemStack.EMPTY);
        }

        public EventContext(String stateName, Map<String, String> params, ItemStack stack) {
            this.stateName = stateName == null ? "" : stateName;
            this.params = params == null ? Map.of() : Map.copyOf(params);
            this.stack = stack == null ? ItemStack.EMPTY : stack;
        }

        public String stateName() {
            return stateName;
        }

        public Map<String, String> params() {
            return params;
        }

        public String param(String name) {
            return params.get(name);
        }

        public ItemStack stack() {
            return stack;
        }

        public boolean canceled() {
            return canceled;
        }

        public void cancel() {
            canceled = true;
        }
    }

    private record Listener(int priority, Callback callback) {}
}
