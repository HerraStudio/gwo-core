package com.sgr792.gwo.content;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/** In-memory index only; ammunition artwork remains in the owning content pack. */
final class AmmoIconPackResources extends AbstractPackResources {
    private static final ResourceLocation MODEL = ResourceLocation.parse("gwo:models/item/ammo.json");
    private final byte[] model;
    AmmoIconPackResources(PackLocationInfo info, byte[] model) { super(info); this.model = model; }
    @Override public IoSupplier<InputStream> getRootResource(String... segments) {
        if (segments.length != 1 || !segments[0].equals("pack.mcmeta")) return null;
        return () -> new ByteArrayInputStream("{\"pack\":{\"pack_format\":34,\"description\":\"GWO ammunition icon index\"}}".getBytes(StandardCharsets.UTF_8));
    }
    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        return type == PackType.CLIENT_RESOURCES && MODEL.equals(id) ? () -> new ByteArrayInputStream(model) : null;
    }
    @Override public void listResources(PackType type, String namespace, String prefix, ResourceOutput output) {
        if (type == PackType.CLIENT_RESOURCES && namespace.equals("gwo") && MODEL.getPath().startsWith(prefix))
            output.accept(MODEL, () -> new ByteArrayInputStream(model));
    }
    @Override public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of("gwo") : Set.of();
    }
    @Override public void close() {}
}
