package com.sgr792.gwo.modular;

import com.sgr792.gwo.content.AmmoContentRegistry;
import com.sgr792.gwo.content.AmmoDefinition;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Resolves gun/ammunition compatibility, including installed caliber-conversion modules. */
public final class GunAmmoResolver {
    private GunAmmoResolver() {
    }

    public static Policy policy(ItemStack gun, GunDefinition definition) {
        return policy(definition, ModuleTree.read(GunData.modulesTag(gun)));
    }

    public static Policy policy(GunDefinition definition, List<ModuleTree.Unit> installedModules) {
        if (definition == null) return new Policy(null, Set.of(), Set.of());
        ResourceLocation defaultAmmo = definition.ammoSettings().defaultAmmo();
        Set<ResourceLocation> accepted = new LinkedHashSet<>(definition.ammoSettings().accepted());
        Set<ResourceLocation> families = new LinkedHashSet<>(definition.ammoSettings().acceptedFamilies());
        for (ModuleTree.Unit unit : installedModules == null ? List.<ModuleTree.Unit>of() : installedModules) {
            GunDefinition.ModuleDefinition module = definition.moduleTree().modules().get(unit.moduleId());
            if (module == null) continue;
            String familyOverride = module.states().get("ammo_family");
            String familyListOverride = module.states().get("accepted_ammo_families");
            String ammoListOverride = module.states().get("accepted_ammo");
            ResourceLocation defaultOverride = parse(module.states().get("default_ammo"));
            if (familyOverride != null || familyListOverride != null || ammoListOverride != null) {
                accepted.clear();
                families.clear();
                addAll(accepted, ammoListOverride);
                addAll(families, familyListOverride);
                ResourceLocation family = parse(familyOverride);
                if (family != null) families.add(family);
            }
            if (defaultOverride != null) defaultAmmo = defaultOverride;
        }
        if (defaultAmmo != null) accepted.add(defaultAmmo);
        return new Policy(defaultAmmo, Set.copyOf(accepted), Set.copyOf(families));
    }

    public static boolean accepts(ItemStack gun, GunDefinition definition, ResourceLocation ammoId) {
        return policy(gun, definition).accepts(ammoId);
    }

    public static List<ResourceLocation> compatibleAmmo(ItemStack gun, GunDefinition definition) {
        return compatibleAmmo(policy(gun, definition));
    }

    private static List<ResourceLocation> compatibleAmmo(Policy policy) {
        List<ResourceLocation> ids = AmmoContentRegistry.ids().stream()
                .filter(policy::accepts)
                .sorted(java.util.Comparator.comparing(ResourceLocation::toString))
                .toList();
        if (policy.defaultAmmo() == null || !ids.contains(policy.defaultAmmo())) return ids;
        List<ResourceLocation> ordered = new ArrayList<>(ids);
        ordered.remove(policy.defaultAmmo());
        ordered.addFirst(policy.defaultAmmo());
        return List.copyOf(ordered);
    }

    public static ResourceLocation selectedAmmo(ItemStack gun, GunDefinition definition) {
        return selectedAmmo(GunData.selectedAmmoType(gun), policy(gun, definition));
    }

    private static ResourceLocation selectedAmmo(ResourceLocation selected, Policy policy) {
        if (policy.accepts(selected)) return selected;
        if (policy.accepts(policy.defaultAmmo())) return policy.defaultAmmo();
        List<ResourceLocation> compatible = compatibleAmmo(policy);
        return compatible.isEmpty() ? null : compatible.getFirst();
    }

    public static ResourceLocation reloadAmmo(ItemStack gun, GunDefinition definition) {
        return reloadAmmoWithPolicy(gun, policy(gun, definition));
    }

    /** The caller may reuse immutable compatibility rules; ammo state is always read live. */
    public static ResourceLocation reloadAmmoWithPolicy(ItemStack gun, Policy policy) {
        return resolveReloadAmmo(policy, GunData.selectedAmmoType(gun), GunData.loadedAmmoType(gun), GunData.ammo(gun));
    }

    static ResourceLocation resolveReloadAmmo(Policy policy, ResourceLocation selected,
                                              ResourceLocation loaded, int rounds) {
        if (policy.accepts(selected)) return selected;
        if (rounds > 0) {
            if (policy.accepts(loaded)) return loaded;
            if (loaded != null) return null;
        }
        return selectedAmmo(selected, policy);
    }

    public static boolean ammoChangePending(ItemStack gun, GunDefinition definition) {
        if (gun == null || gun.isEmpty() || GunData.ammo(gun) <= 0) return false;
        ResourceLocation loaded = GunData.loadedAmmoType(gun);
        ResourceLocation selected = reloadAmmo(gun, definition);
        return loaded != null && selected != null && !loaded.equals(selected);
    }

    private static void addAll(Set<ResourceLocation> target, String csv) {
        if (csv == null || csv.isBlank()) return;
        for (String value : csv.split(",")) {
            ResourceLocation parsed = parse(value);
            if (parsed != null) target.add(parsed);
        }
    }

    private static ResourceLocation parse(String value) {
        return value == null || value.isBlank() ? null : ResourceLocation.tryParse(value.trim());
    }

    public record Policy(ResourceLocation defaultAmmo,
                         Set<ResourceLocation> accepted,
                         Set<ResourceLocation> acceptedFamilies) {
        public boolean accepts(ResourceLocation ammoId) {
            if (ammoId == null) return false;
            if (accepted.contains(ammoId)) return true;
            AmmoDefinition definition = AmmoContentRegistry.get(ammoId);
            return definition != null && acceptedFamilies.contains(definition.family());
        }
    }
}
