package com.sgr792.gwo.item;

import com.sgr792.gwo.modular.ContentGunModule;

/** Dedicated item type for definitions loaded from {@code weapons/melee}. */
public final class ContentMeleeItem extends ContentWeaponItem {
    private static final ContentGunModule RUNTIME_ADAPTER = new ContentGunModule();

    public ContentMeleeItem(Properties properties) {
        super(RUNTIME_ADAPTER, properties);
    }
}
