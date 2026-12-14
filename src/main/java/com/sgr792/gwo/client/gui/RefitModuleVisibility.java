package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.AttachmentSlot;
import com.sgr792.gwo.content.GunDefinition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class RefitModuleVisibility {
    private RefitModuleVisibility() {}

    static Map<String, List<GunDefinition.ModuleDefinition>> groupBySlot(GunDefinition definition) {
        if (definition == null) return Map.of();
        Map<String, List<GunDefinition.ModuleDefinition>> modules = new LinkedHashMap<>();
        definition.moduleTree().modules().values().stream()
                .filter(RefitModuleVisibility::userVisible)
                .sorted(
                        Comparator.comparing(
                                        GunDefinition.ModuleDefinition::slot,
                                        Comparator.nullsLast(String::compareToIgnoreCase))
                                .thenComparing(GunDefinition.ModuleDefinition::id))
                .forEach(
                        module -> {
                            String slot = AttachmentSlot.canonical(module.slot());
                            if (!slot.isBlank()) {
                                modules.computeIfAbsent(slot, ignored -> new ArrayList<>())
                                        .add(module);
                            }
                        });
        modules.replaceAll((slot, values) -> List.copyOf(values));
        return Collections.unmodifiableMap(modules);
    }

    static boolean userVisible(GunDefinition.ModuleDefinition module) {
        return module != null && !module.embedded() && !module.creativeHidden();
    }
}
