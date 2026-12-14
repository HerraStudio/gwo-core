package com.sgr792.gwo.entity.projectile;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Compact material classes shared by the server impact packet and decal atlas. */
public enum BulletImpactMaterial {
    STONE,
    WOOD,
    METAL,
    GLASS,
    DIRT,
    GENERIC,
    SAND,
    BRICK,
    DEEPSLATE,
    CONCRETE,
    TERRACOTTA,
    ICE,
    WOOL,
    OBSIDIAN,
    SANDSTONE,
    PACKED_ICE;

    public boolean usesBlockTint() {
        return this == CONCRETE || this == TERRACOTTA || this == WOOL;
    }

    // Append materials above: the original six ordinals are packet IDs.
    static BulletImpactMaterial classifyVanillaPath(String path) {
        if (path.equals("packed_ice") || path.equals("blue_ice")) return PACKED_ICE;
        if (path.equals("ice") || path.equals("frosted_ice")) return ICE;
        if (path.equals("obsidian") || path.equals("crying_obsidian")) return OBSIDIAN;
        if (path.contains("sandstone")) return SANDSTONE;
        if (path.equals("sand") || path.equals("red_sand") || path.endsWith("_concrete_powder")) return SAND;
        if (path.endsWith("_wool") || path.endsWith("_carpet")) return WOOL;
        if (path.endsWith("_concrete")) return CONCRETE;
        if (path.equals("terracotta") || path.endsWith("_terracotta")) return TERRACOTTA;
        if (path.contains("deepslate") || path.contains("blackstone")) return DEEPSLATE;
        if (path.equals("bricks") || path.startsWith("brick_")) return BRICK;
        return null;
    }

    public static BulletImpactMaterial classify(BlockState state) {
        if (state == null || state.isAir()) return GENERIC;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getNamespace().equals("minecraft")) {
            BulletImpactMaterial specific = classifyVanillaPath(id.getPath());
            if (specific != null) return specific;
        }
        SoundType sound = state.getSoundType();
        if (sound == SoundType.WOOL) return WOOL;
        if (sound == SoundType.SAND) return SAND;
        if (sound == SoundType.DEEPSLATE) return DEEPSLATE;
        if (sound == SoundType.WOOD || sound == SoundType.NETHER_WOOD
                || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD
                || sound == SoundType.LADDER || sound == SoundType.BAMBOO) {
            return WOOD;
        }
        if (sound == SoundType.METAL || sound == SoundType.NETHERITE_BLOCK
                || sound == SoundType.ANVIL || sound == SoundType.COPPER
                || sound == SoundType.CHAIN || sound == SoundType.LANTERN) {
            return METAL;
        }
        if (sound == SoundType.GLASS || sound == SoundType.AMETHYST
                || sound == SoundType.AMETHYST_CLUSTER) {
            return GLASS;
        }
        if (sound == SoundType.GRAVEL || sound == SoundType.GRASS
                || sound == SoundType.SAND || sound == SoundType.SOUL_SAND
                || sound == SoundType.SOUL_SOIL || sound == SoundType.ROOTED_DIRT
                || sound == SoundType.MUD) {
            return DIRT;
        }
        if (sound == SoundType.STONE || sound == SoundType.DEEPSLATE
                || sound == SoundType.TUFF || sound == SoundType.CALCITE
                || sound == SoundType.BASALT || sound == SoundType.NETHERRACK
                || sound == SoundType.NETHER_BRICKS) {
            return STONE;
        }
        return GENERIC;
    }

    public static BulletImpactMaterial byNetworkId(int id) {
        BulletImpactMaterial[] values = values();
        return id >= 0 && id < values.length ? values[id] : GENERIC;
    }
}
