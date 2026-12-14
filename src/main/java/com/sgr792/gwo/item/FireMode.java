package com.sgr792.gwo.item;

import net.minecraft.network.chat.Component;
import java.util.Locale;

public enum FireMode {
    SEMI("semi"),
    BURST("burst"),
    AUTO("auto"),
    CHARGE("charge");

    private final String translationKey;

    FireMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public FireMode next() {
        FireMode[] modes = values();
        return modes[(ordinal() + 1) % modes.length];
    }

    public Component displayName() {
        return Component.translatable("fire_mode.gwo." + translationKey);
    }

    public static FireMode parse(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
