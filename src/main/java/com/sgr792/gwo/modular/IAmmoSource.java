package com.sgr792.gwo.modular;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public interface IAmmoSource {
    int getAmmoLeft(ItemStack stack);
    void setAmmoLeft(ItemStack stack, int ammo);
    int getAmmoCapacity(ItemStack stack);

    default ReloadPlan reloadPlan(ItemStack stack, boolean aiming) {
        int ammo = getAmmoLeft(stack);
        int capacity = getAmmoCapacity(stack);
        if (ammo >= capacity) {
            return ReloadPlan.full(ammo, capacity);
        }
        String state = aiming
                ? (ammo <= 0 ? "reload_empty_ads" : "reload_ads")
                : (ammo <= 0 ? "reload_empty" : "reload");
        return ReloadPlan.allowed(state, capacity, ammo, capacity);
    }

    default void commitReload(ItemStack stack, ReloadPlan plan, ServerPlayer player) {
        if (plan != null && plan.allowed()) {
            setAmmoLeft(stack, plan.expectedAmmo());
        }
    }

    record ReloadPlan(boolean allowed, String stateName, int expectedAmmo, int ammoLeft, int capacity, Reason reason) {
        public static ReloadPlan allowed(String stateName, int expectedAmmo, int ammoLeft, int capacity) {
            return new ReloadPlan(true, stateName, expectedAmmo, ammoLeft, capacity, Reason.ALLOWED);
        }

        public static ReloadPlan full(int ammoLeft, int capacity) {
            return new ReloadPlan(false, "", capacity, ammoLeft, capacity, Reason.FULL);
        }

        public static ReloadPlan missingAmmo(int ammoLeft, int capacity) {
            return new ReloadPlan(false, "", ammoLeft, ammoLeft, capacity, Reason.NO_AMMO);
        }

        public enum Reason {
            ALLOWED,
            FULL,
            NO_AMMO
        }
    }
}
