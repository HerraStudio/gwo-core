package com.sgr792.gwo.item;

import com.sgr792.gwo.modular.Gun;

public class GunItem<T extends Gun> extends ModuleItem<T> {
    public GunItem(T module, Properties properties) {
        super(module, properties);
    }

    public T getGun() {
        return getModule();
    }
}
