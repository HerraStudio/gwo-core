package com.sgr792.gwo.mixin;

import com.sgr792.gwo.content.AmmoContentRegistry;
import com.sgr792.gwo.content.WeaponContentRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rebuild vanilla tab/search contents after a GWO definition reload, even in the same world. */
@Mixin(CreativeModeTabs.class)
public abstract class CreativeModeTabsMixin {
    @Shadow private static CreativeModeTab.ItemDisplayParameters CACHED_PARAMETERS;
    @Unique private static Object gwo$weapons;
    @Unique private static Object gwo$ammo;

    @Inject(method = "tryRebuildTabContents", at = @At("HEAD"))
    private static void gwo$invalidate(FeatureFlagSet features, boolean permissions, HolderLookup.Provider registries,
                                      CallbackInfoReturnable<Boolean> ci) {
        Object weapons = WeaponContentRegistry.definitions();
        Object ammo = AmmoContentRegistry.definitions();
        if (weapons != gwo$weapons || ammo != gwo$ammo) {
            gwo$weapons = weapons;
            gwo$ammo = ammo;
            CACHED_PARAMETERS = null;
        }
    }
}
