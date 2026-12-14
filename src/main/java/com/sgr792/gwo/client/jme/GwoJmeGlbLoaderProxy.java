package com.sgr792.gwo.client.jme;

import com.jme3.asset.AssetInfo;
import com.jme3.material.Material;
import com.jme3.scene.plugins.gltf.GlbLoader;
import java.io.IOException;

public final class GwoJmeGlbLoaderProxy extends GlbLoader {
    private Material safeMaterial;

    public GwoJmeGlbLoaderProxy() {
        super();
    }

    @Override
    public Object load(AssetInfo info) throws IOException {
        safeMaterial = GwoJmeSafeMaterial.install(this);
        return super.load(info);
    }

    @Override
    public Material readMaterial(int materialIndex) {
        return safeMaterial == null ? GwoJmeSafeMaterial.create() : safeMaterial.clone();
    }

}
