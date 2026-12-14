package com.sgr792.gwo.client;

import com.sgr792.gwo.client.runtime.RuntimeGunTaskHandler;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;

/**
 * Bridges task ownership to equip recovery and ADS restrictions. Restrictions belong to a task
 * instance, so cancellation, rejection, completion and pause/resume cannot leave a stale flag.
 */
final class ClientActionCoordinator {
    private final RuntimeGunTaskHandler tasks;
    private final Runnable finishDraw;
    private final Set<String> hipReloadOwners = new HashSet<>();

    ClientActionCoordinator(RuntimeGunTaskHandler tasks, Runnable finishDraw) {
        this.tasks = java.util.Objects.requireNonNull(tasks);
        this.finishDraw = java.util.Objects.requireNonNull(finishDraw);
        tasks.addLifecycleListener(this::onLifecycle);
    }

    void reloadStarted(boolean blocksAim) {
        String owner = tasks.activeOwnerId();
        if (!tasks.hasActiveFamily(com.sgr792.gwo.runtime.ActionCatalog.Family.RELOAD)
                || owner.isBlank()) return;
        if (blocksAim) hipReloadOwners.add(owner);
        else hipReloadOwners.remove(owner);
    }

    boolean blocksAiming() {
        return hipReloadOwners.contains(tasks.activeOwnerId());
    }

    void finishRecovery(String operation, ItemStack gun) {
        recoveryFinished(tasks.finishRecovery(operation, gun));
    }

    void recoveryFinished(RuntimeGunTaskHandler.ExternalActionResult result) {
        if (result.interrupted() && "raise".equals(result.interruptedTask())) {
            finishDraw.run();
        }
    }

    private void onLifecycle(RuntimeGunTaskHandler.LifecycleSnapshot snapshot) {
        switch (snapshot.status()) {
            case COMPLETED, CANCELED -> hipReloadOwners.remove(snapshot.instanceId());
            default -> { }
        }
    }
}
