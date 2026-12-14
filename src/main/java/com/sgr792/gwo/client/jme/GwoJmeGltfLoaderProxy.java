package com.sgr792.gwo.client.jme;

import com.jme3.asset.AssetInfo;
import com.jme3.material.Material;
import com.jme3.scene.plugins.gltf.GltfLoader;
import java.io.IOException;
import java.util.Locale;

public final class GwoJmeGltfLoaderProxy extends GltfLoader {
    private Material safeMaterial;

    public GwoJmeGltfLoaderProxy() {
        super();
    }

    @Override
    public Object load(AssetInfo info) throws IOException {
        String name = info == null || info.getKey() == null ? "" : info.getKey().getName();
        if (name.toLowerCase(Locale.ROOT).endsWith(".glb")) {
            return new GwoJmeGlbLoaderProxy().load(info);
        }
        safeMaterial = GwoJmeSafeMaterial.install(this);
        return super.load(info);
    }

    @Override
    public Material readMaterial(int materialIndex) {
        return safeMaterial == null ? GwoJmeSafeMaterial.create() : safeMaterial.clone();
    }

}
