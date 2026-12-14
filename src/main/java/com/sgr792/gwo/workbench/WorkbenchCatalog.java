package com.sgr792.gwo.workbench;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = "gwo")
public record WorkbenchCatalog(List<WorkbenchRecipe> recipes, List<ItemStack> previews, byte[] payload) {
    static final int MAX_PAYLOAD_BYTES = 1_000_000 - Long.BYTES; // The wire message also carries the block position.
    private static final Logger LOG = LogUtils.getLogger();
    private static List<WorkbenchRecipe> source;
    private static WorkbenchCatalog catalog;
    private static WeakReference<RegistryAccess> catalogRegistry = new WeakReference<>(null);

    @SubscribeEvent
    public static void prepare(OnDatapackSyncEvent event) {
        WorkbenchRecipes.catalog(event.getPlayerList().getServer().registryAccess());
    }

    @SubscribeEvent
    public static synchronized void release(ServerStoppedEvent event) {
        catalogRegistry.clear();
        source = null;
        catalog = null;
    }

    List<ItemStack> copyPreviews() {
        return previews.stream().map(ItemStack::copy).toList();
    }

    static synchronized WorkbenchCatalog of(RegistryAccess registries, List<WorkbenchRecipe> recipes) {
        if (catalogRegistry.get() == registries && source == recipes) return catalog;
        var validated = validate(recipes);
        var data = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            data.writeVarInt(validated.recipes.size());
            for (int i = 0; i < validated.recipes.size(); i++) {
                data.writeUtf(validated.recipes.get(i).json(), 8192);
                ItemStack.STREAM_CODEC.encode(data, validated.previews.get(i));
                if (data.readableBytes() > MAX_PAYLOAD_BYTES) break;
            }
            for (var recipe : validated.recipes) {
                if (data.readableBytes() > MAX_PAYLOAD_BYTES) break;
                data.writeUtf(recipe.sourcePack(), 255);
            }
            if (data.readableBytes() > MAX_PAYLOAD_BYTES) {
                LOG.error("Workbench menu exceeds 1 MB; reduce recipe metadata");
                catalog = null;
            } else {
                byte[] bytes = new byte[data.readableBytes()];
                data.readBytes(bytes);
                catalog = new WorkbenchCatalog(validated.recipes, validated.previews, bytes);
            }
            catalogRegistry = new WeakReference<>(registries);
            source = recipes;
            return catalog;
        } finally {
            data.release();
        }
    }

    record Validated(List<WorkbenchRecipe> recipes, List<ItemStack> previews) {}

    static Validated validate(List<WorkbenchRecipe> recipes) {
        List<WorkbenchRecipe> valid = new ArrayList<>();
        List<ItemStack> previews = new ArrayList<>();
        for (var recipe : recipes) {
            try {
                var preview = recipe.result();
                for (var input : recipe.inputs()) {
                    if (input.kind().equals("item") && !BuiltInRegistries.ITEM.containsKey(input.id()))
                        throw new IllegalArgumentException("Unknown item " + input.id());
                    if (!input.kind().equals("tag") && input.display().isEmpty())
                        throw new IllegalArgumentException("Empty ingredient");
                }
                valid.add(recipe);
                previews.add(preview);
            } catch (RuntimeException failure) {
                LOG.warn("Invalid workbench recipe {}: {}", recipe.id(), failure.getMessage());
            }
        }
        return new Validated(List.copyOf(valid), List.copyOf(previews));
    }
}
