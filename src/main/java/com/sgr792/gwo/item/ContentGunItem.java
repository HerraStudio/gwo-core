package com.sgr792.gwo.item;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Dedicated firearm item. Only this type exposes server shooting entry points. */
public final class ContentGunItem extends ContentWeaponItem {
    private static final ContentGunModule MODULE = new ContentGunModule();

    public ContentGunItem(Properties properties) {
        super(MODULE, properties);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks) {
        return getModule().serverShoot(player, gun, chargeTicks);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks,
                               float gunKickPitch, float gunKickYaw) {
        return getModule().serverShoot(player, gun, chargeTicks, gunKickPitch, gunKickYaw);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks, boolean aiming,
                               float gunKickPitch, float gunKickYaw) {
        return getModule().serverShoot(player, gun, chargeTicks, aiming, gunKickPitch, gunKickYaw);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks, boolean aiming,
                               float gunKickPitch, float gunKickYaw, Vec3 aimDirection) {
        return getModule().serverShoot(player, gun, chargeTicks, aiming, gunKickPitch, gunKickYaw, aimDirection);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks, boolean aiming,
                               float gunKickPitch, float gunKickYaw, Vec3 aimDirection,
                               long fireEventId) {
        return getModule().serverShoot(player, gun, chargeTicks, aiming,
                gunKickPitch, gunKickYaw, aimDirection, fireEventId);
    }

    public boolean triggerShot(ServerPlayer player, ItemStack gun, int chargeTicks, boolean aiming,
                               float aimingProgress, float gunKickPitch, float gunKickYaw,
                               Vec3 aimDirection, long fireEventId) {
        return getModule().serverShoot(player, gun, chargeTicks, aiming, aimingProgress,
                gunKickPitch, gunKickYaw, aimDirection, fireEventId);
    }

    public boolean fireSingle(ServerPlayer player, ItemStack gun, GunDefinition definition,
                              float charge, boolean burstContinuation) {
        return getModule().fireSingle(player, gun, definition, charge, burstContinuation);
    }
}
