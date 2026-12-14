package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.List;

final class RefitStatsCache {
    private GunDefinition definition;
    private List<ModuleTree.Unit> before = List.of(), after = List.of();
    private List<RefitStatComparison.Row> rows = List.of();
    List<RefitStatComparison.Row> get(GunDefinition current, List<ModuleTree.Unit> baseline, List<ModuleTree.Unit> preview) {
        if (definition != current || rows.isEmpty() || !before.equals(baseline) || !after.equals(preview)) {
            definition = current;
            before = ModuleTree.read(ModuleTree.write(baseline));
            after = ModuleTree.read(ModuleTree.write(preview));
            rows = RefitStatComparison.compare(current, before, after);
        }
        return rows;
    }
}
