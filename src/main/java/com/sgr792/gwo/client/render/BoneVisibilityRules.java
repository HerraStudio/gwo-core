package com.sgr792.gwo.client.render;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

/** Pure hierarchy helpers shared by context-sensitive bone visibility rules. */
public final class BoneVisibilityRules {
    private BoneVisibilityRules() {
    }

    public static boolean inConfiguredSubtree(String boneName, Set<String> roots,
                                              Function<String, String> parentResolver) {
        if (boneName == null || roots == null || roots.isEmpty()) return false;
        String current = boneName;
        Set<String> visited = new HashSet<>();
        while (current != null && !current.isBlank() && visited.add(current)) {
            if (roots.contains(current)) return true;
            current = parentResolver == null ? null : parentResolver.apply(current);
        }
        return false;
    }
}
