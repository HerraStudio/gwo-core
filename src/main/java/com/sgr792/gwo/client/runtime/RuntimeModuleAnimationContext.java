package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RuntimeModuleAnimationContext {
    private RuntimeModuleAnimationContext() {
    }

    public static Map<String, String> states(List<InstalledModule> modules) {
        if (modules == null || modules.isEmpty()) return Map.of();
        Map<String, String> states = new HashMap<>();
        for (InstalledModule module : modules) {
            if (module == null || blank(module.moduleId())) continue;
            publish(states, "module.node." + safe(module.nodeId()) + ".", module);
            publish(states, "module." + module.moduleId() + ".", module);
            if (!blank(module.slot())) {
                publish(states, "module.slot." + module.slot() + ".", module);
                states.put("slot." + module.slot() + ".module", module.moduleId());
                states.put("slot." + module.slot() + ".installed", "true");
                states.put("module.slot." + module.slot() + ".count",
                        Integer.toString(1 + parseInt(states.get("module.slot." + module.slot() + ".count"))));
                states.put("module.slot." + module.slot() + ".node", safe(module.nodeId()));
            }
            if (!blank(module.type())) {
                publish(states, "module.type." + module.type() + ".", module);
                states.put("module.type." + module.type() + ".count",
                        Integer.toString(1 + parseInt(states.get("module.type." + module.type() + ".count"))));
                states.put("module.type." + module.type() + ".node", safe(module.nodeId()));
            }
        }
        return Map.copyOf(states);
    }

    public static List<String> debugLines(List<InstalledModule> modules) {
        if (modules == null || modules.isEmpty()) return List.of("module.graph: none");
        List<String> lines = new ArrayList<>();
        lines.add("module.graph: " + modules.size() + " installed");
        for (InstalledModule module : modules) {
            if (module == null) continue;
            lines.add("module.node: " + safe(module.nodeId())
                    + " slot=" + safe(module.slot())
                    + " type=" + safe(module.type())
                    + " parent=" + safe(module.parent())
                    + " anchor=" + safe(module.anchor()));
        }
        return List.copyOf(lines);
    }

    public static List<String> debugLinesFromTree(List<ModuleTree.Unit> units,
                                                  Map<String, GunDefinition.ModuleDefinition> definitions) {
        if (units == null || units.isEmpty() || definitions == null || definitions.isEmpty()) {
            return List.of("module.graph: none");
        }
        return debugLines(units.stream()
                .map(unit -> installed(unit, definitions.get(unit.moduleId())))
                .filter(module -> module != null)
                .toList());
    }

    public static Map<String, String> statesFromTree(List<ModuleTree.Unit> units,
                                                     Map<String, GunDefinition.ModuleDefinition> definitions) {
        if (units == null || units.isEmpty() || definitions == null || definitions.isEmpty()) return Map.of();
        List<InstalledModule> modules = units.stream()
                .map(unit -> installed(unit, definitions.get(unit.moduleId())))
                .filter(module -> module != null)
                .toList();
        return PoseStateMap.installedModuleStates(states(modules));
    }

    private static InstalledModule installed(ModuleTree.Unit unit, GunDefinition.ModuleDefinition definition) {
        if (unit == null || definition == null) return null;
        String slot = blank(unit.slotName()) ? definition.slot() : unit.slotName();
        String type = blank(unit.type()) ? definition.type() : unit.type();
        String anchor = blank(unit.anchorNode()) ? definition.anchorNode() : unit.anchorNode();
        return new InstalledModule(unit.nodeId(), definition.id(), slot, type, anchor, unit.parentId(),
                definition.states());
    }

    private static void publish(Map<String, String> states, String prefix, InstalledModule module) {
        states.put(prefix + "id", module.moduleId());
        states.put(prefix + "installed", "true");
        states.put(prefix + "slot", safe(module.slot()));
        states.put(prefix + "type", safe(module.type()));
        states.put(prefix + "anchor", safe(module.anchor()));
        states.put(prefix + "parent", safe(module.parent()));
        module.states().forEach((key, value) -> {
            if (!blank(key) && value != null) {
                states.put(prefix + "state." + key, value);
            }
        });
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static int parseInt(String value) {
        if (value == null || value.isBlank()) return 0;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public record InstalledModule(String nodeId, String moduleId, String slot, String type, String anchor,
                                  String parent, Map<String, String> states) {
        public InstalledModule {
            states = states == null ? Map.of() : Map.copyOf(states);
        }
    }
}
