package com.sgr792.gwo.content;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

public final class WeaponContentRegistry extends SimplePreparableReloadListener<Map<ResourceLocation, WeaponDefinition>> {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Map<ResourceLocation, WeaponDefinition> weapons = Map.of();
    private static volatile Map<ResourceLocation, GunDefinition> runtimeDefinitions = Map.of();

    public static GunDefinition get(ResourceLocation id) {
        WeaponDefinition definition = definition(id);
        return definition == null ? null : definition.runtime();
    }

    public static WeaponDefinition definition(ResourceLocation id) {
        return id == null ? null : weapons.get(id);
    }

    public static FirearmDefinition firearm(ResourceLocation id) {
        WeaponDefinition definition = definition(id);
        return definition instanceof FirearmDefinition firearm ? firearm : null;
    }

    public static MeleeWeaponDefinition melee(ResourceLocation id) {
        WeaponDefinition definition = definition(id);
        return definition instanceof MeleeWeaponDefinition melee ? melee : null;
    }

    public static Set<ResourceLocation> ids() {
        return weapons.keySet();
    }

    public static Map<ResourceLocation, GunDefinition> definitions() {
        return runtimeDefinitions;
    }

    public static Map<ResourceLocation, WeaponDefinition> weaponDefinitions() {
        return weapons;
    }

    public static void installBootstrapDefinitions(Map<ResourceLocation, WeaponDefinition> loaded) {
        if (!loaded.isEmpty()) {
            install(loaded);
            LOGGER.info("Bootstrapped {} gwo content-pack weapon definitions", loaded.size());
        }
    }

    public static int reloadExternalDefinitions() throws java.io.IOException {
        ContentManifest.invalidate();
        Map<ResourceLocation, WeaponDefinition> loaded = ExternalContentPacks.scanDefinitions();
        install(loaded);
        LOGGER.info("Reloaded {} gwo external content-pack weapon definitions", loaded.size());
        return loaded.size();
    }

    @Override
    protected Map<ResourceLocation, WeaponDefinition> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, WeaponDefinition> loaded = new HashMap<>();
        try {
            loaded.putAll(ExternalContentPacks.scanDefinitions());
        } catch (Exception exception) {
            LOGGER.error("Failed to reload external gwo content packs", exception);
        }
        return Map.copyOf(loaded);
    }

    @Override
    protected void apply(Map<ResourceLocation, WeaponDefinition> loaded, ResourceManager manager, ProfilerFiller profiler) {
        ContentManifest.invalidate();
        install(loaded);
        LOGGER.info("Loaded {} gwo content-pack weapon definitions", loaded.size());
    }

    static void install(Map<ResourceLocation, WeaponDefinition> loaded) {
        Map<ResourceLocation, WeaponDefinition> immutable = Map.copyOf(loaded);
        Map<ResourceLocation, GunDefinition> runtimes = new HashMap<>();
        immutable.forEach((id, definition) -> runtimes.put(id, definition.runtime()));
        weapons = immutable;
        runtimeDefinitions = Map.copyOf(runtimes);
    }
}
