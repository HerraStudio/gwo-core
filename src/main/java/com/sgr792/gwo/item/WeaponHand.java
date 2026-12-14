package com.sgr792.gwo.item;

/** A firing mechanism within one weapon item, not the player's inventory hand. */
public enum WeaponHand {
    SINGLE, LEFT, RIGHT;

    public String suffix() { return name().toLowerCase(java.util.Locale.ROOT); }

    public static WeaponHand decode(int value) {
        if (value < 0 || value >= values().length) throw new IllegalArgumentException("Invalid weapon hand: " + value);
        return values()[value];
    }
}
