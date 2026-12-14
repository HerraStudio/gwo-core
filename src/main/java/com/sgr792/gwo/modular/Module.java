package com.sgr792.gwo.modular;

import net.minecraft.resources.ResourceLocation;

public abstract class Module implements IModular {
    private final ResourceLocation id;
    private Object boundItem;

    protected Module(ResourceLocation id) {
        this.id = id;
        ModuleRegister.register(this);
    }

    @Override
    public ResourceLocation id() {
        return id;
    }

    @Override
    public boolean bindItem(Object item) {
        if (boundItem != null && boundItem != item) {
            return false;
        }
        boundItem = item;
        return true;
    }

}
