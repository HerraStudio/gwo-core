package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.CreativeContentIndex;
import com.sgr792.gwo.content.GunDefinition;

final class RefitWeaponTypeLabels {
    private static final String PREFIX = "gui.gwo.refit.armory.weapon_type.";

    private RefitWeaponTypeLabels() {
    }

    static String translationKey(GunDefinition definition) {
        String category = CreativeContentIndex.gunCategory(
                definition == null ? "assault_rifle" : definition.creativeCategory());
        return PREFIX + category;
    }
}
