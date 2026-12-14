package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.client.runtime.RuntimeAnimationEvents;
import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.GunData;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class ClientAnimationTasks {
    private ClientAnimationTasks() {
    }

    public static void play(String state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || state == null || state.isBlank()) return;
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof ContentWeaponItem) || GunData.contentId(stack) == null) return;
        state = aimingReloadState(state, minecraft, stack);
        if (isDuplicateReloadConfirmation(state)) {
            return;
        }
        var dispatch = RuntimeAnimationEvents.dispatch(state, stack, false);
        RuntimeGunClient.INSTANCE.events().dispatch(dispatch.eventType(),
                new com.sgr792.gwo.client.runtime.RuntimeAnimationEventBus.EventContext(
                        state, dispatch.params(), stack.copy()));
    }

    private static boolean isDuplicateReloadConfirmation(String state) {
        return com.sgr792.gwo.animation.WeaponAnimationNames.isReload(state)
                && GunAnimationHandler.INSTANCE.channel(GunAnimationHandler.RELOAD) != null;
    }

    private static String aimingReloadState(String state, Minecraft minecraft, ItemStack stack) {
        boolean aiming = com.sgr792.gwo.client.input.ClientInputEventHandler.aimRequested();
        if (!aiming) return state;
        var definition = com.sgr792.gwo.content.WeaponContentRegistry.get(GunData.contentId(stack));
        return definition == null ? state : definition.pairedAimActions().getOrDefault(state, state);
    }
}
