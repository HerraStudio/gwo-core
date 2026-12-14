package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Keeps rapid-fire ammo prediction stable while older inventory slot updates are in flight. */
public final class ClientAmmoPrediction {
    private static final Map<String, Prediction> PREDICTIONS = new HashMap<>();

    private ClientAmmoPrediction() {
    }

    public static int ammo(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        if (GunData.dualWield(stack)) return ClientDualAmmoPrediction.ammo(stack, com.sgr792.gwo.item.WeaponHand.LEFT)
                + ClientDualAmmoPrediction.ammo(stack, com.sgr792.gwo.item.WeaponHand.RIGHT);
        return current(GunData.identityId(stack), GunData.ammo(stack));
    }

    /** Returns ammo before the shot and records the locally consumed round. */
    public static int consume(ItemStack stack, long requestId) {
        if (stack == null || stack.isEmpty()) return 0;
        String identityId = GunData.identityId(stack);
        int before = consume(identityId, GunData.ammo(stack), requestId);
        if (before > 0) {
            GunData.setAmmo(stack, before - 1);
        }
        return before;
    }

    /** Reasserts the prediction after an older vanilla inventory synchronization overwrote the stack. */
    public static void reapply(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (GunData.dualWield(stack)) { ClientDualAmmoPrediction.reapply(stack); return; }
        String identityId = GunData.identityId(stack);
        int predicted = current(identityId, GunData.ammo(stack));
        if (predicted != GunData.ammo(stack)) {
            GunData.setAmmo(stack, predicted);
        }
    }

    public static void reconcile(String identityId, long requestId) {
        if (identityId == null || identityId.isBlank() || requestId <= 0L) return;
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            if (prediction != null && requestId >= prediction.latestRequestId()) {
                PREDICTIONS.remove(identityId);
            }
        }
    }

    public static void clear() {
        ClientDualAmmoPrediction.clear();
        synchronized (PREDICTIONS) {
            PREDICTIONS.clear();
        }
    }

    static int current(String identityId, int observedAmmo) {
        int safeObserved = Math.max(0, observedAmmo);
        if (identityId == null || identityId.isBlank()) return safeObserved;
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            return prediction == null ? safeObserved : prediction.ammo();
        }
    }

    static int consume(String identityId, int observedAmmo, long requestId) {
        int safeObserved = Math.max(0, observedAmmo);
        if (identityId == null || identityId.isBlank() || requestId <= 0L) return safeObserved;
        synchronized (PREDICTIONS) {
            Prediction previous = PREDICTIONS.get(identityId);
            int before = previous == null ? safeObserved : previous.ammo();
            if (before <= 0) return 0;
            PREDICTIONS.put(identityId, new Prediction(before - 1,
                    Math.max(requestId, previous == null ? 0L : previous.latestRequestId())));
            return before;
        }
    }

    static boolean hasPrediction(String identityId) {
        synchronized (PREDICTIONS) {
            return PREDICTIONS.containsKey(identityId);
        }
    }

    private record Prediction(int ammo, long latestRequestId) {
    }
}
