package com.sgr792.gwo.client;

import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.runtime.ClientDualAmmoPrediction;
import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.item.WeaponHand;
import net.minecraft.world.item.ItemStack;

/** Independent triggers and magazines share locomotion and reload. */
final class ClientDualWieldController {
    private String identity = "";
    private final boolean[] down = new boolean[2], pending = new boolean[2];
    private final ClientFiringController firing;
    ClientDualWieldController(ClientFiringController firing) { this.firing = firing; }

    void clear() {
        identity = "";
        java.util.Arrays.fill(down, false);
        java.util.Arrays.fill(pending, false);
    }

    void tick(ItemStack gun, GunDefinition definition, boolean left, boolean right) {
        if (definition == null || !definition.dualWield()) { clear(); return; }
        String current = GunData.identityId(gun);
        if (!identity.equals(current)) { clear(); identity = current; }
        boolean automatic = GunData.mode(gun) == FireMode.AUTO;
        boolean[] pressed = {left, right};
        WeaponHand[] hands = {WeaponHand.LEFT, WeaponHand.RIGHT};
        var channels = RuntimeGunClient.INSTANCE.animations();
        boolean blocked = RuntimeGunClient.INSTANCE.tasks().blockShoot();
        for (int i = 0; i < 2; i++) {
            String suffix = hands[i].suffix();
            if (!pressed[i]) pending[i] = false;
            else if (!down[i] || (automatic && ClientDualAmmoPrediction.ammo(gun, hands[i]) > 0)) pending[i] = true;
            down[i] = pressed[i];
            if (blocked) channels.clear("fire_" + suffix);
            if (pending[i] && firing.triggerDualShot(gun, definition, hands[i])) pending[i] = false;
            String emptyChannel = "empty_" + suffix;
            boolean empty = ClientDualAmmoPrediction.ammo(gun, hands[i]) <= 0
                    && !RuntimeGunClient.INSTANCE.tasks().hasActiveTask("reload");
            if (empty && channels.channel(emptyChannel) == null)
                GunAnimationHandler.INSTANCE.startState(emptyChannel, definition, gun);
            else if (!empty) channels.clear(emptyChannel);
        }
    }
}
