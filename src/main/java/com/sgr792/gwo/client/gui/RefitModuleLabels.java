package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.AttachmentSlot;
import com.sgr792.gwo.content.GunDefinition;

import java.util.Locale;
import java.util.Map;

final class RefitModuleLabels {
    private static final Map<String, String> SLOT_NAMES =
            Map.ofEntries(
                    Map.entry("muzzle", "gui.gwo.refit.slot.muzzle"),
                    Map.entry("handguard", "gui.gwo.refit.slot.handguard"),
                    Map.entry("underbarrel", "gui.gwo.refit.slot.underbarrel"),
                    Map.entry("grip", "gui.gwo.refit.slot.grip"),
                    Map.entry("barrel", "gui.gwo.refit.slot.barrel"),
                    Map.entry("laser", "gui.gwo.refit.slot.laser"),
                    Map.entry("sight", "gui.gwo.refit.slot.sight"),
                    Map.entry("stock", "gui.gwo.refit.slot.stock"),
                    Map.entry("comb", "gui.gwo.refit.slot.comb"),
                    Map.entry("rear_grip", "gui.gwo.refit.slot.rear_grip"),
                    Map.entry("magazine", "gui.gwo.refit.slot.magazine"),
                    Map.entry("trigger", "gui.gwo.refit.slot.trigger"),
                    Map.entry("bolt", "gui.gwo.refit.slot.bolt"),
                    Map.entry("bipod", "gui.gwo.refit.slot.bipod"),
                    Map.entry("casing", "gui.gwo.refit.slot.casing"),
                    Map.entry(AttachmentSlot.COSMETIC, "gui.gwo.refit.slot.cosmetic"),
                    Map.entry("ammo", "gui.gwo.refit.slot.ammo"));

    static String slotTranslationKey(String slot) {
        return SLOT_NAMES.get(AttachmentSlot.canonical(slot));
    }

    private RefitModuleLabels() {}

    static String localized(GunDefinition.ModuleDefinition module, String languageCode) {
        if (module == null) return "";
        boolean chinese =
                languageCode != null && languageCode.toLowerCase(Locale.ROOT).startsWith("zh_");
        String primary = chinese ? module.displayName() : module.displayNameEn();
        String fallback = chinese ? module.displayNameEn() : module.displayName();
        if (primary != null && !primary.isBlank()) return primary;
        if (fallback != null && !fallback.isBlank()) return fallback;
        return shortId(module.id());
    }

    static String shortId(String id) {
        if (id == null) return "";
        int index = id.lastIndexOf(':');
        return index >= 0 ? id.substring(index + 1) : id;
    }
}
