package com.sgr792.gwo.client.camera;

import com.sgr792.gwo.content.GunDefinition;

public record RecoilData(GunDefinition definition, GunDefinition.RecoilSettings settings) {
    public static RecoilData from(GunDefinition definition) {
        return new RecoilData(definition, definition.recoilSettings());
    }

    public GunDefinition.RecoilProfile profile(float aimingProgress) {
        return settings.profile(aimingProgress);
    }
}
