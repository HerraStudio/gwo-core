package com.sgr792.gwo.item;

import com.sgr792.gwo.modular.ContentGunModule;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Shared item surface for first-person GWO weapons.
 *
 * <p>This class owns only the common rendering/animation adapter. Firearm actions remain on
 * {@link ContentGunItem}; independent melee items deliberately expose no shooting API.</p>
 */
public abstract class ContentWeaponItem extends GunItem<ContentGunModule> {
    protected ContentWeaponItem(ContentGunModule module, Properties properties) {
        super(module, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack weapon = player.getItemInHand(hand);
        if (GunData.contentId(weapon) == null) return InteractionResultHolder.fail(weapon);
        return InteractionResultHolder.consume(weapon);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72_000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
