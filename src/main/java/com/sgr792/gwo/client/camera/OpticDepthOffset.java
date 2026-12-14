package com.sgr792.gwo.client.camera;

import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.content.ModuleStateValues;
import com.sgr792.gwo.modular.IGunModule;
import com.sgr792.gwo.modular.ModuleTree;

final class OpticDepthOffset {
    private OpticDepthOffset() {}

    static float resolve(
            String sight, ClientModuleTreeCache.Snapshot snapshot, GunDefinition definition) {
        if (sight == null
                || sight.isBlank()
                || "none".equalsIgnoreCase(sight)
                || IGunModule.NONE.equalsIgnoreCase(sight)) return 0.0F;
        ModuleTree.Unit unit = snapshot.sight(sight);
        var module = unit == null ? null : definition.moduleTree().modules().get(unit.moduleId());
        return module == null
                ? 0.0F
                : ModuleStateValues.decimal(module.states(), "ads_depth_offset", 0.0F);
    }
}
