package com.sgr792.gwo.modular;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * Resolves a logical weapon action to the state supplied by installed modules.
 *
 * <p>This class deliberately lives outside the client package: mechanical timing on the
 * server must resolve the same module override as visual playback on the client.</p>
 */
public final class ModuleActionStateResolver {
    public static final String STATE_PREFIX = "animation_override.";

    private ModuleActionStateResolver() {
    }

    public static String resolve(ItemStack stack, String logicalState, GunDefinition definition) {
        List<ModuleTree.Unit> units = stack == null || stack.isEmpty()
                ? List.of() : ModuleTree.read(GunData.modulesTag(stack));
        return resolve(units, logicalState, definition);
    }

    public static String resolve(List<ModuleTree.Unit> units, String logicalState,
                                 GunDefinition definition) {
        if (logicalState == null || logicalState.isBlank() || definition == null
                || definition.moduleTree() == null || !definition.moduleTree().enabled()) {
            return logicalState;
        }
        String resolved = logicalState;
        String key = STATE_PREFIX + logicalState;
        for (ModuleTree.Unit unit : units == null ? List.<ModuleTree.Unit>of() : units) {
            GunDefinition.ModuleDefinition module = definition.moduleTree().modules().get(unit.moduleId());
            if (module == null) continue;
            String candidate = module.states().get(key);
            if (valid(candidate, definition)) resolved = candidate;
        }
        return resolved;
    }

    public static boolean valid(String state, GunDefinition definition) {
        return state != null && !state.isBlank() && definition != null
                && definition.animationController().channel(state) != null;
    }
}
