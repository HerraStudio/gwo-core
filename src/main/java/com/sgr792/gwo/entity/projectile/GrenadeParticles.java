package com.sgr792.gwo.entity.projectile;

import com.sgr792.gwo.GwoMod;
import net.minecraft.core.particles.ParticleType;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Carried by vanilla's explosion packet, including its cancellation and tracking behavior. */
public final class GrenadeParticles {
    private static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, GwoMod.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, ParticleType<GrenadeBlastOptions>> BLAST =
            TYPES.register("grenade_blast", () -> new ParticleType<GrenadeBlastOptions>(true) {
                @Override public MapCodec<GrenadeBlastOptions> codec() { return GrenadeBlastOptions.CODEC; }
                @Override public StreamCodec<RegistryFriendlyByteBuf, GrenadeBlastOptions> streamCodec() {
                    return GrenadeBlastOptions.STREAM_CODEC;
                }
            });

    private GrenadeParticles() {}
    public static void register(IEventBus bus) { TYPES.register(bus); }
}
