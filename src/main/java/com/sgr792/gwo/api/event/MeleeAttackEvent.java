package com.sgr792.gwo.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.ICancellableEvent;

/** Server acceptance of a melee swing. Actual hits are reported by WeaponDamageEvent. */
public abstract class MeleeAttackEvent extends WeaponEvent {
    private final String actionId, animationState;
    protected MeleeAttackEvent(ServerPlayer p, ItemStack w, String actionId, String animationState) {
        super(p, w); this.actionId = actionId; this.animationState = animationState;
    }
    public String getActionId() { return actionId; }
    public String getAnimationState() { return animationState; }
    public static final class Pre extends MeleeAttackEvent implements ICancellableEvent {
        public Pre(ServerPlayer p, ItemStack w, String a, String s) { super(p, w, a, s); }
    }
    public static final class Post extends MeleeAttackEvent {
        public Post(ServerPlayer p, ItemStack w, String a, String s) { super(p, w, a, s); }
    }
}
