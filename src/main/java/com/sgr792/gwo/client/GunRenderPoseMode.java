package com.sgr792.gwo.client;

import net.minecraft.world.item.ItemDisplayContext;

final class GunRenderPoseMode {
    private GunRenderPoseMode() {
    }

    static boolean usesRuntimePoseGraph(ItemDisplayContext context, boolean modifyScreenRender) {
        return !modifyScreenRender
                && (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
    }

    static boolean usesStaticDisplayPose(ItemDisplayContext context,
                                         boolean modifyScreenRender, boolean stowed) {
        return modifyScreenRender || stowed
                || context == ItemDisplayContext.FIXED
                || context == ItemDisplayContext.GROUND;
    }

    static boolean usesStaticThirdPersonBase(ItemDisplayContext context) {
        return context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }
}
