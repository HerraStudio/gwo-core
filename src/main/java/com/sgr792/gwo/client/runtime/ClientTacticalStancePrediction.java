package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Keeps the HUD and ADS target responsive while the server validates a V-key toggle. */
public final class ClientTacticalStancePrediction {
    private static final Map<String, Prediction> PREDICTIONS = new HashMap<>();

    private ClientTacticalStancePrediction() {
    }

    public static boolean enabled(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String identityId = GunData.identityId(stack);
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            return prediction == null ? GunData.tacticalStanceEnabled(stack) : prediction.enabled();
        }
    }

    public static void predict(ItemStack stack, boolean enabled, long requestId) {
        if (stack == null || stack.isEmpty() || requestId <= 0L) return;
        String identityId = GunData.identityId(stack);
        if (identityId == null || identityId.isBlank()) return;
        synchronized (PREDICTIONS) {
            Prediction previous = PREDICTIONS.get(identityId);
            if (previous == null || requestId >= previous.requestId()) {
                PREDICTIONS.put(identityId, new Prediction(enabled, requestId));
            }
        }
    }

    public static void reconcile(String identityId, long requestId) {
        if (identityId == null || identityId.isBlank() || requestId <= 0L) return;
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            if (prediction != null && requestId >= prediction.requestId()) {
                PREDICTIONS.remove(identityId);
            }
        }
    }

    public static void clear() {
        synchronized (PREDICTIONS) {
            PREDICTIONS.clear();
        }
    }

    private record Prediction(boolean enabled, long requestId) {
    }
}
