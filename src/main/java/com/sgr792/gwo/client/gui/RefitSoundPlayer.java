package com.sgr792.gwo.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Non-positional UI audio. Missing definitions deliberately remain silent. */
final class RefitSoundPlayer {
    private RefitSoundPlayer() {}

    static void play(RefitSoundEvent event) {
        if (event == null) return;
        var manager = Minecraft.getInstance().getSoundManager();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gwo", event.path());
        var definition = manager.getSoundEvent(id);
        if (definition == null && event == RefitSoundEvent.REMOVE) {
            id = ResourceLocation.fromNamespaceAndPath("gwo", RefitSoundEvent.CONFIRM.path());
            definition = manager.getSoundEvent(id);
        }
        if (definition == null || definition.getWeight() == 0) return;
        manager.play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), 1.0F));
    }
}
