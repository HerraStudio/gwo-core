package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.item.WeaponHand;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Each pistol acknowledges its own clicks; a right-shot reply cannot erase a pending left shot. */
public final class ClientDualAmmoPrediction {
    private record Key(String identity, WeaponHand hand) {}
    private record Prediction(int ammo, long request) {}
    private static final Map<Key, Prediction> pending = new HashMap<>();
    private static final Map<Key, Long> acknowledged = new HashMap<>();
    private ClientDualAmmoPrediction() {}

    public static int ammo(ItemStack stack, WeaponHand hand) {
        Prediction p = pending.get(new Key(GunData.identityId(stack), hand));
        return p == null ? GunData.handAmmo(stack, hand) : p.ammo();
    }

    public static void consume(ItemStack stack, WeaponHand hand, long request) {
        int after = Math.max(0, ammo(stack, hand) - 1);
        pending.put(new Key(GunData.identityId(stack), hand), new Prediction(after, request));
        GunData.setHandAmmo(stack, hand, after);
    }

    public static boolean reconcile(ItemStack stack, String identity, WeaponHand hand, long request, int count) {
        Key key = new Key(identity, hand);
        Prediction p = pending.get(key);
        if (request <= acknowledged.getOrDefault(key, 0L) || p != null && request < p.request()) return false;
        acknowledged.put(key, request);
        pending.remove(key);
        if (!stack.isEmpty() && count >= 0) GunData.setHandAmmo(stack, hand, count);
        return true;
    }

    public static void reapply(ItemStack stack) {
        if (!GunData.dualWield(stack)) return;
        int left = ammo(stack, WeaponHand.LEFT), right = ammo(stack, WeaponHand.RIGHT);
        if (left != GunData.handAmmo(stack, WeaponHand.LEFT) || right != GunData.handAmmo(stack, WeaponHand.RIGHT))
            GunData.setDualAmmo(stack, left, right);
    }

    public static void reloaded(String identity) {
        pending.keySet().removeIf(key -> key.identity().equals(identity));
    }

    public static void clear() { pending.clear(); acknowledged.clear(); }
}
