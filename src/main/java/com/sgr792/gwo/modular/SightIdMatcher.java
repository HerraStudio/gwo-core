package com.sgr792.gwo.modular;

public final class SightIdMatcher {
    private SightIdMatcher() {}

    /** Bare IDs from older packs can match a path. Two explicit namespaces must agree. */
    public static boolean matches(String activeSight, String candidate) {
        if (activeSight == null || candidate == null) return false;
        String active = activeSight.trim();
        String value = candidate.trim();
        if (active.isEmpty() || value.isEmpty()) return false;
        if (active.equals(value)) return true;
        int activeColon = active.indexOf(':');
        int valueColon = value.indexOf(':');
        if (nodeSuffix(active, activeColon, value) || nodeSuffix(value, valueColon, active)) return true;
        if (activeColon >= 0 && valueColon >= 0) return false;
        String activePath = activeColon >= 0 ? active.substring(activeColon + 1) : active;
        String valuePath = valueColon >= 0 ? value.substring(valueColon + 1) : value;
        return !activePath.isBlank() && activePath.equals(valuePath);
    }

    // Hierarchical node names can contain a qualified ID. Never strip part of a resource path.
    private static boolean nodeSuffix(String value, int colon, String suffix) {
        int offset = value.length() - suffix.length();
        if (offset <= 0 || value.charAt(offset - 1) != '/') return false;
        return (colon < 0 || colon >= offset || suffix.indexOf(':') >= 0)
                && value.regionMatches(offset, suffix, 0, suffix.length());
    }

    public static ModuleTree.Unit find(String active, Iterable<ModuleTree.Unit> units) {
        if (active == null || active.isBlank() || IGunModule.NONE.equalsIgnoreCase(active)) return null;
        String id = active.trim();
        ModuleTree.Unit exactModule = null;
        ModuleTree.Unit alias = null;
        for (ModuleTree.Unit unit : units) {
            if (id.equals(unit.nodeId())) return unit;
            if (exactModule == null && id.equals(unit.moduleId())) exactModule = unit;
            if (alias == null && matchesUnit(id, unit.nodeId(), unit.moduleId())) alias = unit;
        }
        return exactModule != null ? exactModule : alias;
    }

    public static boolean matchesUnit(String active, String nodeId, String moduleId) {
        if (active == null) return false;
        // An unqualified node alias cannot erase a conflict between two qualified module IDs.
        if (active.indexOf(':') >= 0 && moduleId != null && moduleId.indexOf(':') >= 0) {
            return matches(active, moduleId) || (nodeId != null && nodeId.indexOf(':') >= 0 && matches(active, nodeId));
        }
        return matches(active, nodeId) || matches(active, moduleId);
    }
}
