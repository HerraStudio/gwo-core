package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import com.sgr792.gwo.modular.ModuleTreeEditor;
import java.util.List;
import java.util.Locale;

final class RefitPreviewModules {
    private RefitPreviewModules() {
    }

    static List<ModuleTree.Unit> installPreview(List<ModuleTree.Unit> units, GunDefinition definition,
                                                GunDefinition.ModuleDefinition module, String rootNodeId) {
        if (module == null || definition == null || rootNodeId == null || rootNodeId.isBlank()) {
            return units == null ? List.of() : List.copyOf(units);
        }
        return ModuleTreeEditor.installReplacingSlot(units, definition, module, rootNodeId);
    }

    static boolean same(List<ModuleTree.Unit> left, List<ModuleTree.Unit> right) {
        if (left == null || right == null) return left == right;
        if (left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            ModuleTree.Unit a = left.get(i);
            ModuleTree.Unit b = right.get(i);
            if (!a.nodeId().equals(b.nodeId())
                    || !a.parentId().equals(b.parentId())
                    || !a.moduleId().equals(b.moduleId())
                    || !a.slotName().equals(b.slotName())) {
                return false;
            }
        }
        return true;
    }

    static GunDefinition.ModuleDefinition moduleForSlot(List<ModuleTree.Unit> units,
                                                         GunDefinition definition, String slot) {
        if (units == null || definition == null || slot == null || slot.isBlank()) return null;
        String canonicalSlot = slot.toLowerCase(Locale.ROOT);
        for (ModuleTree.Unit unit : units) {
            if (!canonicalSlot.equals(unit.slotName().toLowerCase(Locale.ROOT))) continue;
            GunDefinition.ModuleDefinition module = definition.moduleTree().modules().get(unit.moduleId());
            if (module != null) return module;
        }
        return null;
    }
}
