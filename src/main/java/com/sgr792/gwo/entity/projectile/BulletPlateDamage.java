package com.sgr792.gwo.entity.projectile;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.armor.ArmorPlateSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** A single torso impact. The damage pipeline decides whether it reaches the plate. */
@EventBusSubscriber(modid = GwoMod.MOD_ID)
public final class BulletPlateDamage extends DamageSource {
    private final ServerPlayer target;
    private final float penetration;
    private ArmorPlateSystem.Absorption absorption;

    BulletPlateDamage(DamageSource source, ServerPlayer target, float penetration) {
        super(source.typeHolder(), source.getDirectEntity(), source.getEntity());
        this.target = target;
        this.penetration = penetration;
    }

    ArmorPlateSystem.Absorption absorption() {
        return absorption;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void absorb(LivingDamageEvent.Pre event) {
        if (!(event.getSource() instanceof BulletPlateDamage hit) || event.getEntity() != hit.target
                || hit.absorption != null || event.getNewDamage() <= 0) return;
        hit.absorption = ArmorPlateSystem.absorb(hit.target, event.getNewDamage(), hit.penetration);
        if (hit.absorption.hitPlate()) {
            event.setNewDamage(hit.absorption.healthDamage());
            ArmorPlateSystem.sync(hit.target);
        }
    }
}
