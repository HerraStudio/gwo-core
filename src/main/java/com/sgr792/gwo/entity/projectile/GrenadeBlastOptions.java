package com.sgr792.gwo.entity.projectile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Carries visual scale in the existing vanilla explosion packet. */
public record GrenadeBlastOptions(float power) implements ParticleOptions {
    public static final MapCodec<GrenadeBlastOptions> CODEC = Codec.floatRange(0, 8)
            .optionalFieldOf("power", 2.5F).xmap(GrenadeBlastOptions::new, GrenadeBlastOptions::power);
    public static final StreamCodec<RegistryFriendlyByteBuf, GrenadeBlastOptions> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.FLOAT, GrenadeBlastOptions::power, GrenadeBlastOptions::new);

    public GrenadeBlastOptions {
        if (!Float.isFinite(power) || power < 0 || power > 8)
            throw new IllegalArgumentException("Grenade blast power must be finite and between 0 and 8");
    }

    @Override public ParticleType<GrenadeBlastOptions> getType() { return GrenadeParticles.BLAST.get(); }
}
