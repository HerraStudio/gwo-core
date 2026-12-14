package com.sgr792.gwo.client.jme;

import com.jme3.scene.plugins.gltf.GltfLoader;
import java.lang.reflect.Field;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.shader.VarType;
import com.jme3.texture.Texture;

public final class GwoJmeSafeMaterial {
    private GwoJmeSafeMaterial() {
    }

    static Material install(GltfLoader loader) {
        Material material = create();
        try {
            Field field = GltfLoader.class.getDeclaredField("defaultMat");
            field.setAccessible(true);
            field.set(loader, material.clone());
        } catch (ReflectiveOperationException ignored) {
            // readMaterial still supplies a runtime material on jME versions without this field.
        }
        return material;
    }

    static Material create() {
        return new LenientMaterial();
    }

    public static final class LenientMaterial extends Material {
        public LenientMaterial() {
        }

        @Override
        public void setParam(String name, VarType type, Object value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setParam(String name, Object value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setTextureParam(String name, VarType type, Texture value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setTexture(String name, Texture value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setColor(String name, ColorRGBA value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setFloat(String name, float value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setFloat(String name, Float value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public void setBoolean(String name, boolean value) {
            // gwo ignores glTF materials and supplies textures at render time.
        }

        @Override
        public Material clone() {
            return new LenientMaterial();
        }
    }
}
