package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.content.AttachmentSlot;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class RefitModProgress {
    private RefitModProgress() {
    }

    static Progress calculate(Map<String, GunDefinition.ModuleDefinition> definitions,
                              List<ModuleTree.Unit> units,
                              List<String> visibleSlots) {
        if (definitions == null || definitions.isEmpty() || visibleSlots == null || visibleSlots.isEmpty()) {
            return new Progress(0, 0);
        }
        Set<String> allowedSlots = normalizedSlots(visibleSlots);
        int capacity = allowedSlots.size();
        Set<String> upgradeSlots = new HashSet<>();
        for (GunDefinition.ModuleDefinition module : definitions.values()) {
            if (!RefitModuleVisibility.userVisible(module)) continue;
            String slot = canonicalSlot(module.slot());
            if (slot.isBlank() || !allowedSlots.contains(slot) || module.defaultInstalled()) continue;
            upgradeSlots.add(slot);
        }

        Set<String> installedSlots = new HashSet<>();
        if (units != null) {
            for (ModuleTree.Unit unit : units) {
                GunDefinition.ModuleDefinition module = definitions.get(unit.moduleId());
                if (!RefitModuleVisibility.userVisible(module) || module.defaultInstalled()) continue;
                String slot = canonicalSlot(module.slot());
                if (upgradeSlots.contains(slot)) {
                    installedSlots.add(slot);
                }
            }
        }
        return new Progress(Math.min(installedSlots.size(), capacity), capacity);
    }

    private static Set<String> normalizedSlots(List<String> slots) {
        Set<String> normalized = new HashSet<>();
        for (String slot : slots) {
            String value = canonicalSlot(slot);
            if (!value.isBlank() && !"ammo".equals(value)) {
                normalized.add(value);
            }
        }
        return normalized;
    }

    private static String canonicalSlot(String slot) {
        return AttachmentSlot.canonical(slot);
    }

    record Progress(int installed, int capacity) {}
}
