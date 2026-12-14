package com.sgr792.gwo.client.render.fx.muzzleFlash;

public final class MuzzleEntry {
    private final String name;
    private final String boneName;
    private final float scale;
    private final MuzzleFlash muzzleFlash;
    public boolean enabled = true;

    public MuzzleEntry(String name, String boneName, float scale, MuzzleFlash muzzleFlash) {
        this.name = name;
        this.boneName = boneName;
        this.scale = scale;
        this.muzzleFlash = muzzleFlash;
    }

    public String name() {
        return name;
    }

    public String boneName() {
        return boneName;
    }

    public float scale() {
        return scale;
    }

    public MuzzleFlash muzzleFlash() {
        return muzzleFlash;
    }
}
