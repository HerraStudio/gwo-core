package com.sgr792.gwo.client.render.charm;

import com.sgr792.gwo.client.render.TransparentNodeMatcher;
import com.sgr792.gwo.content.GunDefinition;

/** Classifies avatar charm meshes without assigning the surrounding chain material to them. */
public final class PlayerAvatarSurfaceResolver {
    private PlayerAvatarSurfaceResolver() {}

    public static boolean enabled(GunDefinition.ModuleDefinition module) {
        return module != null && Boolean.parseBoolean(
                module.states().getOrDefault("player_avatar_enabled", "false"));
    }

    public static Surface surface(GunDefinition.ModuleDefinition module,
                                  String boneName, String meshName) {
        if (!enabled(module)) return Surface.NONE;
        if (matches(module.states().get("player_avatar_head_nodes"), boneName, meshName)) {
            return Surface.HEAD;
        }
        if (matches(module.states().get("player_avatar_name_nodes"), boneName, meshName)) {
            return Surface.NAME;
        }
        return Surface.NONE;
    }

    private static boolean matches(String configured, String boneName, String meshName) {
        if (configured == null || configured.isBlank()) return false;
        for (String value : configured.split("[,;\\s]+")) {
            if (value.isBlank()) continue;
            if (value.equalsIgnoreCase(boneName) || value.equalsIgnoreCase(meshName)
                    || TransparentNodeMatcher.matchesPathSegment(boneName, value)
                    || TransparentNodeMatcher.matchesPathSegment(meshName, value)) return true;
        }
        return false;
    }

    public enum Surface {
        NONE,
        HEAD,
        NAME
    }
}
