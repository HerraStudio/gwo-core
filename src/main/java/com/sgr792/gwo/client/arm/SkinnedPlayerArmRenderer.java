package com.sgr792.gwo.client.arm;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.context.GunRenderSession;
import com.sgr792.gwo.client.render.gpu.GltfRenderMaterial;
import com.sgr792.gwo.client.render.gpu.WeightedGltfMeshRenderer;
import com.sgr792.gwo.content.GunDefinition;
import java.util.Set;

/** Player-skin meshes animated by the weapon's complete shoulder/finger palette. */
public final class SkinnedPlayerArmRenderer {
    private static final Set<String> PARTS = Set.of("L_MALE", "L_SLIM", "L_MALE_LAYER", "L_SLIM_LAYER",
            "R_MALE", "R_SLIM", "R_MALE_LAYER", "R_SLIM_LAYER");

    private SkinnedPlayerArmRenderer() {}

    public static boolean isArmMesh(String name) {
        return part(name) != null;
    }

    public static boolean selected(String name, boolean slim) {
        String part = part(name);
        return part != null && part.contains(slim ? "_SLIM" : "_MALE");
    }

    private static String part(String name) {
        if (name == null) return null;
        if (PARTS.contains(name)) return name;
        // jME expands a glTF node/mesh/primitive into a full scene path.
        // Match a complete authored node segment, never a substring of a gun part.
        int start = 0;
        while (start < name.length()) {
            int end = name.indexOf('/', start);
            if (end < 0) end = name.length();
            String segment = name.substring(start, end);
            if (PARTS.contains(segment)) return segment;
            start = end + 1;
        }
        return null;
    }

    public static boolean supports(GunDefinition definition, GltfModelCache.BakedGltfModel model) {
        if (definition == null || model == null || model.hasNativePose() || !definition.firstPersonArms()
                || definition.armSettings() == null || !definition.armSettings().enabled()
                || definition.armSettings().model() == null
                || !definition.armSettings().model().equals(definition.gltfModel())) return false;
        return WeightedGltfMeshRenderer.deformingMeshes(model).stream().anyMatch(SkinnedPlayerArmRenderer::isArmMesh);
    }

    public static boolean supports(GunRenderSession session) {
        return session != null && readyModel(session.definition()) != null;
    }

    static GltfModelCache.BakedGltfModel readyModel(GunDefinition definition) {
        if (definition == null || definition.armSettings() == null) return null;
        // getGun filters embedded arms out; get keeps the weighted player meshes.
        // Both cache entries retain the same named skeleton, so the gun pose can drive the arms.
        var model = GltfModelCache.getIfReady(definition.armSettings().model());
        return supports(definition, model) ? model : null;
    }

    public static void render(GunRenderSession session) {
        if (session == null || session.renderContext() == null || !session.renderContext().firstPerson()
                || com.sgr792.gwo.compat.IrisCompat.isRenderingShadowPass()) return;
        var model = readyModel(session.definition());
        if (model == null) return;
        var skin = FirstPersonPlayerArmRenderer.skinTexture();
        if (skin == null) return;
        boolean slim = FirstPersonPlayerArmRenderer.isSlimPlayer();
        WeightedGltfMeshRenderer.renderMeshes(model, session.renderContext(),
                GltfRenderMaterial.of(skin), skin, name -> selected(name, slim),
                session.poseSampler()::global, (bone, mesh) -> false, false);
    }
}
