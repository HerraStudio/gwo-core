package com.sgr792.gwo.modular.fire;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public interface IGwoFireMode {
    static int rpmToDelaySteps(int rpm) {
        long safeRpm = Math.max(1, rpm);
        return Math.max(1, (int) ((60_000L + safeRpm * 5L - 1L) / (safeRpm * 5L)));
    }

    static int millisToDelaySteps(long milliseconds) {
        long safeMilliseconds = Math.max(1L, milliseconds);
        return Math.max(1, (int) ((safeMilliseconds + 4L) / 5L));
    }

    static int configuredDelaySteps(int rpm, int shotCooldownMs, int automaticIntervalMs) {
        return Math.max(rpmToDelaySteps(rpm), Math.max(
                millisToDelaySteps(shotCooldownMs), millisToDelaySteps(automaticIntervalMs)));
    }

    FireMode mode();

    default int modifyRpm(int baseRpm) {
        return baseRpm;
    }

    default int fireDelaySteps(GunDefinition definition) {
        return configuredDelaySteps(modifyRpm(definition.rpm()),
                definition.shotCooldownMs(), definition.automaticIntervalMs());
    }

    default boolean shouldStopAfterClientShot(GunDefinition definition, int fireCount) {
        return true;
    }

    boolean triggerServerShoot(ContentGunModule gun, ServerPlayer player, ItemStack stack,
                               GunDefinition definition, ServerGunFireContext context);
}
