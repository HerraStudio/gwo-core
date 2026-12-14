package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.AttachmentSlot;

/** Stable resource-pack event names; no audio assets are required. */
public enum RefitSoundEvent {
    OPEN("open"), HOVER("hover"), ENTER_SLOT("enter_slot"), BACK("back"),
    CONFIRM("confirm"), REMOVE("remove"),
    BARREL("install.barrel"), STOCK("install.stock"), MAGAZINE("install.magazine"),
    SIGHT("install.sight"), MUZZLE("install.muzzle"), UNDERBARREL("install.underbarrel"),
    GRIP("install.grip"), LASER("install.laser"), AMMO("install.ammo");

    private final String path;

    RefitSoundEvent(String suffix) {
        this.path = "ui.refit." + suffix;
    }

    public String path() {
        return this.path;
    }

    public static RefitSoundEvent installed(String slot) {
        return switch (AttachmentSlot.canonical(slot)) {
            case "barrel" -> BARREL;
            case "stock" -> STOCK;
            case "magazine" -> MAGAZINE;
            case "sight", "optic" -> SIGHT;
            case "muzzle" -> MUZZLE;
            case "handguard", "underbarrel", "grip", "bipod" -> UNDERBARREL;
            case "rear_grip", "comb" -> GRIP;
            case "laser" -> LASER;
            case "ammo" -> AMMO;
            default -> CONFIRM;
        };
    }
}
