package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.content.GunDefinition;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.ItemStack;

/**
 * Optional context bridge for external gameplay systems.
 *
 * <p>Extensions may expose conditions under {@code module.extension.<id>.*}. They cannot write
 * core weapon state, own animation layers, or introduce unregistered finite actions. This keeps
 * ladder, parachute, throwable and similar player-ASM concerns outside GWO's weapon core.</p>
 */
public final class WeaponContextExtensions {
    private static final Map<String, Provider> PROVIDERS = new ConcurrentHashMap<>();

    private WeaponContextExtensions() {
    }

    public static void register(String id, Provider provider) {
        String normalized = normalize(id);
        if (normalized.isBlank()) throw new IllegalArgumentException("Weapon context extension id is blank");
        if (provider == null) throw new IllegalArgumentException("Weapon context extension provider is null");
        Provider previous = PROVIDERS.putIfAbsent(normalized, provider);
        if (previous != null && previous != provider) {
            throw new IllegalArgumentException("Weapon context extension '" + normalized
                    + "' is already registered");
        }
    }

    public static void unregister(String id) {
        PROVIDERS.remove(normalize(id));
    }

    public static Map<String, String> values(ItemStack stack, GunDefinition definition) {
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        PROVIDERS.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Map<String, String> supplied = entry.getValue().values(stack, definition);
            if (supplied == null) return;
            String prefix = "module.extension." + entry.getKey() + ".";
            supplied.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(value -> {
                String key = value.getKey() == null ? "" : value.getKey().trim().toLowerCase(java.util.Locale.ROOT);
                if (key.isBlank() || key.indexOf('.') >= 0) {
                    throw new IllegalArgumentException("Weapon context extension '" + entry.getKey()
                            + "' produced invalid local key '" + value.getKey() + "'");
                }
                values.put(prefix + key, value.getValue() == null ? "" : value.getValue());
            });
        });
        return Map.copyOf(values);
    }

    private static String normalize(String id) {
        return id == null ? "" : id.trim().toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "_");
    }

    @FunctionalInterface
    public interface Provider {
        Map<String, String> values(ItemStack stack, GunDefinition definition);
    }
}
