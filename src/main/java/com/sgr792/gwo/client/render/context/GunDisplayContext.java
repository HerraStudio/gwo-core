package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.render.GwoRenderPass;
import net.minecraft.world.item.ItemDisplayContext;

/** Stateless classification shared by every gun-render entry point. */
public final class GunDisplayContext {
    private GunDisplayContext() {
    }

    public static GwoRenderPass renderPass(ItemDisplayContext context,
                                           boolean stowed,
                                           boolean modifyScreen) {
        if (stowed) return GwoRenderPass.WORLD_ITEM;
        if (modifyScreen) return GwoRenderPass.MODIFY_SCREEN;
        if (isFirstPerson(context)) return GwoRenderPass.FIRST_PERSON;
        return isWorldDisplayContext(context) ? GwoRenderPass.WORLD_ITEM : GwoRenderPass.GUI_ITEM;
    }

    public static boolean isWorldDisplayContext(ItemDisplayContext context) {
        return isFirstPerson(context)
                || isThirdPerson(context)
                || context == ItemDisplayContext.GROUND
                || context == ItemDisplayContext.FIXED;
    }

    public static boolean isFirstPerson(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
    }

    public static boolean isThirdPerson(ItemDisplayContext context) {
        return context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }
}
