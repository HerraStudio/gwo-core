package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import com.sgr792.gwo.modular.ModuleTreeEditor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class RefitAttachmentPreflight {
    private RefitAttachmentPreflight() {
    }

    static Result evaluate(List<ModuleTree.Unit> current, GunDefinition definition,
                           GunDefinition.ModuleDefinition requested, String rootNodeId) {
        if (definition == null || requested == null || rootNodeId == null || rootNodeId.isBlank()) {
            return Result.blocked("invalid attachment request");
        }
        Map<String, GunDefinition.ModuleDefinition> definitions = definition.moduleTree().modules();
        List<ModuleTree.Unit> installed = ModuleTreeEditor.installReplacingSlot(
                current, definition, requested, rootNodeId);
        if (installed.stream().noneMatch(unit -> requested.id().equals(unit.moduleId()))) {
            return Result.blocked("no compatible parent mount");
        }

        Set<String> installedIds = moduleIds(installed);
        List<String> missing = requested.dependsOn().stream()
                .filter(dependency -> !installedIds.contains(dependency))
                .toList();
        if (!missing.isEmpty()) {
            return Result.blocked("missing dependency: " + String.join(", ", missing));
        }

        Set<String> removed = new LinkedHashSet<>();
        for (String installedId : installedIds) {
            if (installedId.equals(requested.id())) continue;
            GunDefinition.ModuleDefinition other = definitions.get(installedId);
            if (requested.conflictsWith().contains(installedId)
                    || other != null && other.conflictsWith().contains(requested.id())) {
                removed.add(installedId);
            }
        }

        List<ModuleTree.Unit> proposed = ModuleTreeEditor.removeModules(installed, removed);
        boolean changed;
        do {
            changed = false;
            Set<String> remainingIds = moduleIds(proposed);
            List<String> invalidDependents = new ArrayList<>();
            for (ModuleTree.Unit unit : proposed) {
                if (unit.moduleId().equals(requested.id()) || unit.parentId().isBlank()) continue;
                GunDefinition.ModuleDefinition module = definitions.get(unit.moduleId());
                if (module != null && module.dependsOn().stream().anyMatch(dep -> !remainingIds.contains(dep))) {
                    invalidDependents.add(unit.moduleId());
                }
            }
            if (!invalidDependents.isEmpty()) {
                changed = removed.addAll(invalidDependents);
                proposed = ModuleTreeEditor.removeModules(proposed, Set.copyOf(invalidDependents));
            }
        } while (changed);

        if (proposed.stream().noneMatch(unit -> requested.id().equals(unit.moduleId()))) {
            return Result.blocked("attachment was removed by its own compatibility rules");
        }
        return new Result(true, "", List.copyOf(proposed), List.copyOf(removed));
    }

    private static Set<String> moduleIds(List<ModuleTree.Unit> units) {
        Set<String> ids = new LinkedHashSet<>();
        if (units != null) units.forEach(unit -> ids.add(unit.moduleId()));
        return ids;
    }

    record Result(boolean installable, String reason, List<ModuleTree.Unit> proposedUnits,
                  List<String> removedModuleIds) {
        static Result blocked(String reason) {
            return new Result(false, reason == null ? "incompatible attachment" : reason, List.of(), List.of());
        }

        boolean requiresConfirmation() {
            return !this.removedModuleIds.isEmpty();
        }
    }
}
