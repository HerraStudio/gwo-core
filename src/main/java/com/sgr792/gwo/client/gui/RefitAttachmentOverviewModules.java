package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import java.util.Map;

final class RefitAttachmentOverviewModules {
    private RefitAttachmentOverviewModules() {}

    static boolean showInstalledCard(String moduleId, Map<String, GunDefinition.ModuleDefinition> modules) {
        if (moduleId == null || moduleId.isBlank()) return false;
        GunDefinition.ModuleDefinition module = modules == null ? null : modules.get(moduleId);
        return module == null || (RefitModuleVisibility.userVisible(module) && !module.defaultInstalled());
    }
}
