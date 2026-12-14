package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.item.GunData;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Keeps the selector pose on the requested mode while server acknowledgement is in flight. */
public final class ClientFireModePrediction {
    private static final Map<String, Prediction> PREDICTIONS = new HashMap<>();

    private ClientFireModePrediction() {
    }

    public static FireMode mode(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return FireMode.SEMI;
        return current(GunData.identityId(stack), GunData.mode(stack));
    }

    public static void predict(ItemStack stack, FireMode target, long requestId) {
        if (stack == null || stack.isEmpty()) return;
        predict(GunData.identityId(stack), target, requestId);
    }

    static void predict(String identityId, FireMode target, long requestId) {
        if (identityId == null || identityId.isBlank() || target == null || requestId <= 0L) return;
        synchronized (PREDICTIONS) {
            Prediction previous = PREDICTIONS.get(identityId);
            if (previous == null || requestId >= previous.latestRequestId()) {
                PREDICTIONS.put(identityId, new Prediction(target, requestId));
            }
        }
    }

    static FireMode current(String identityId, FireMode observed) {
        FireMode fallback = observed == null ? FireMode.SEMI : observed;
        if (identityId == null || identityId.isBlank()) return fallback;
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            return prediction == null ? fallback : prediction.mode();
        }
    }

    /** Returns true when the latest pending selector prediction was released. */
    public static boolean reconcile(String identityId, long requestId) {
        if (identityId == null || identityId.isBlank() || requestId <= 0L) return false;
        synchronized (PREDICTIONS) {
            Prediction prediction = PREDICTIONS.get(identityId);
            if (prediction == null || requestId < prediction.latestRequestId()) return false;
            PREDICTIONS.remove(identityId);
            return true;
        }
    }

    public static void clear() {
        synchronized (PREDICTIONS) {
            PREDICTIONS.clear();
        }
    }

    static boolean hasPrediction(String identityId) {
        synchronized (PREDICTIONS) {
            return PREDICTIONS.containsKey(identityId);
        }
    }

    private record Prediction(FireMode mode, long latestRequestId) {
    }
}
