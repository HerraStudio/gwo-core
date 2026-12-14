package com.sgr792.gwo.content;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.item.GunData;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public final class ContentEvents {
    private ContentEvents() {}

    @SubscribeEvent
    public static void migrateNamesOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            GunData.migrateLocalizedName(player.getInventory().getItem(slot));
        }
    }

    @SubscribeEvent
    public static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new ContentReload());
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("gwo")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                        .then(Commands.literal("firearm").then(Commands.argument("firearm_id", StringArgumentType.string())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        WeaponContentRegistry.weaponDefinitions().entrySet().stream()
                                                .filter(entry -> entry.getValue() instanceof FirearmDefinition)
                                                .map(entry -> entry.getKey().toString()), builder))
                                .executes(context -> give(context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "firearm_id"), GiveType.FIREARM))))
                        .then(Commands.literal("melee").then(Commands.argument("melee_id", StringArgumentType.string())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        WeaponContentRegistry.weaponDefinitions().entrySet().stream()
                                                .filter(entry -> entry.getValue() instanceof MeleeWeaponDefinition)
                                                .map(entry -> entry.getKey().toString()), builder))
                                .executes(context -> give(context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "melee_id"), GiveType.MELEE))))
                        .then(Commands.literal("ammo").then(Commands.argument("ammo_id", StringArgumentType.string())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        AmmoContentRegistry.ids().stream().map(ResourceLocation::toString), builder))
                                .executes(context -> giveAmmo(context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "ammo_id"))))))
                .then(Commands.literal("reload")
                        .executes(context -> reloadContent(context.getSource()))));
    }

    private static int reloadContent(net.minecraft.commands.CommandSourceStack source) {
        try {
            int count = ContentManifest.installVerified(ContentReload.read());
            com.sgr792.gwo.network.ModPayloads.recheckContent(source.getServer().getPlayerList().getPlayers());
            source.sendSuccess(() -> Component.literal("Reloaded " + count + " gwo content definitions."), true);
            return count;
        } catch (Exception exception) {
            source.sendFailure(Component.literal("Failed to reload gwo content: " + exception.getMessage()));
            return 0;
        }
    }

    private static int give(ServerPlayer player, String rawId, GiveType type) {
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        WeaponDefinition weapon = WeaponContentRegistry.definition(id);
        GunDefinition definition = weapon == null ? null : weapon.runtime();
        boolean typeMatches = type == GiveType.FIREARM
                ? weapon instanceof FirearmDefinition
                : weapon instanceof MeleeWeaponDefinition;
        if (id == null || definition == null || !typeMatches) {
            return 0;
        }
        ItemStack stack;
        switch (type) {
            case FIREARM, MELEE -> {
                stack = GwoMod.weaponStack(id);
                GunData.initialize(stack, id, definition);
            }
            default -> throw new IllegalStateException();
        }
        player.getInventory().placeItemBackInInventory(stack);
        return 1;
    }

    private static int giveAmmo(ServerPlayer player, String rawId) {
        ResourceLocation id = ResourceLocation.tryParse(rawId);
        AmmoDefinition definition = AmmoContentRegistry.get(id);
        if (id == null || definition == null) {
            return 0;
        }
        ItemStack stack = new ItemStack(GwoMod.AMMO.get(), definition.maxStackSize());
        GunData.initializeContentItem(stack, id, definition.displayName().getString(), definition.modelData());
        player.getInventory().placeItemBackInInventory(stack);
        return 1;
    }

    private enum GiveType { FIREARM, MELEE }
}
