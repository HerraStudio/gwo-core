package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.item.GunData;
import net.minecraft.world.item.ItemStack;

/** A reload-local magazine role; never changes the weapon or chamber round count. */
public record ReloadMagazineVisual(String root, int rounds) {
    public static final String ROOT = "reload_magazine_visual_root";
    public static final String ROUNDS = "reload_magazine_visual_rounds";
    public static final ReloadMagazineVisual NONE = new ReloadMagazineVisual("", -1);

    public static void assign(RuntimeTaskVariables variables, String root, String role) {
        if (variables.getString(RuntimeGunTasks.RELOAD_IDENTITY, "").isBlank()) return;
        if (root == null || root.isBlank()) return;
        int rounds = switch (role) {
            case "new" -> variables.getInt(RuntimeGunTasks.RELOAD_EXPECTED_AMMO, 0);
            case "old" -> variables.getInt(RuntimeGunTasks.RELOAD_AMMO_BEFORE, 0);
            default -> -1;
        };
        if (rounds < 0) return;
        variables.setString(ROOT, root);
        variables.setInt(ROUNDS, rounds);
    }

    public static ReloadMagazineVisual resolve(ItemStack stack, boolean firstPerson) {
        if (!firstPerson || stack == null || stack.isEmpty()) return NONE;
        return resolve(RuntimeGunClient.INSTANCE.tasks().variables(), GunData.identityId(stack));
    }

    static ReloadMagazineVisual resolve(RuntimeTaskVariables variables, String identity) {
        if (identity == null || identity.isBlank()
                || !identity.equals(variables.getString(RuntimeGunTasks.RELOAD_IDENTITY, ""))) return NONE;
        String root = variables.getString(ROOT, "");
        return root.isBlank() ? NONE : new ReloadMagazineVisual(root, variables.getInt(ROUNDS, 0));
    }

    public static void clear(RuntimeTaskVariables variables) {
        variables.remove(ROOT);
        variables.remove(ROUNDS);
    }
}
