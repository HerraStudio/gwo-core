package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import java.util.List;

final class RefitAttachmentDetailModules {
    private RefitAttachmentDetailModules() {}

    static List<GunDefinition.ModuleDefinition> cards(List<GunDefinition.ModuleDefinition> modules) {
        if (modules == null || modules.isEmpty()) return List.of();
        return modules.stream()
                .filter(RefitModuleVisibility::userVisible)
                .filter(module -> !module.defaultInstalled())
                .toList();
    }
}
