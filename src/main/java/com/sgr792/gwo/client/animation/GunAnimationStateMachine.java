package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.item.ContentWeaponItem;
import com.sgr792.gwo.item.FireMode;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.client.runtime.RuntimeAnimationChannelHandler;
import com.sgr792.gwo.content.GunDefinition;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class GunAnimationStateMachine {
    public static final String INPUT_FIRE = "input_fire";

    private GunAnimationStateMachine() {}

    public static String resolveShootState(ItemStack stack, GunDefinition definition, int ammoBeforeShot,
                                           boolean aiming, boolean chargedShot) {
        return resolveShootSelection(stack, definition, ammoBeforeShot, aiming, chargedShot).state();
    }

    public static AnimationStateSelector.Selection resolveShootSelection(
            ItemStack stack, GunDefinition definition, int ammoBeforeShot,
            boolean aiming, boolean chargedShot) {
        return resolveInputSelection(INPUT_FIRE, stack, definition, ammoBeforeShot, aiming, chargedShot);
    }

    /**
     * Uses the published ADS state rather than a delayed callback's instantaneous key value.
     * A shot fired while aim-out is still visually above halfway remains an aimed shot.
     */
    public static boolean resolveShotAiming(boolean aimingTarget, float aimingProgress) {
        return aimingTarget || aimingProgress >= 0.5F;
    }

    public static String resolveInput(String input, ItemStack stack, GunDefinition definition, int ammoBeforeShot,
                                      boolean aiming, boolean chargedShot) {
        return resolveInputSelection(input, stack, definition, ammoBeforeShot, aiming, chargedShot).state();
    }

    private static AnimationStateSelector.Selection resolveInputSelection(
            String input, ItemStack stack, GunDefinition definition, int ammoBeforeShot,
            boolean aiming, boolean chargedShot) {
        if (!INPUT_FIRE.equals(input)) {
            return new AnimationStateSelector.Selection(input == null || input.isBlank() ? "" : input, 0.0F);
        }
        boolean lastRound = ammoBeforeShot == 1;
        String fallback;
        if (chargedShot) {
            fallback = lastRound ? GunAnimationHandler.CHARGE_FIRE_LAST : GunAnimationHandler.CHARGE_FIRE;
        } else if (lastRound) {
            fallback = aiming ? GunAnimationHandler.FIRE_LAST_ADS : GunAnimationHandler.FIRE_LAST;
        } else {
            fallback = aiming ? GunAnimationHandler.AIM_FIRE
                    : definition == null ? GunAnimationHandler.FIRE : definition.fireAnimation().clip();
        }
        AnimationStateSelector.Context context = AnimationStateSelector.Context
                .capture(stack, definition, aiming)
                .withShot(ammoBeforeShot, aiming, chargedShot);
        return AnimationStateSelector.resolve("fire", fallback, stack, definition, context);
    }

    public static Sample sample(ItemStack stack, ItemDisplayContext context) {
        if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return new Sample("idle", worldSeconds());
        }
        if (context == ItemDisplayContext.GROUND) {
            return new Sample("idle", worldSeconds());
        }
        if (context != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            return new Sample("idle", worldSeconds());
        }

        RuntimeAnimationChannelHandler.Sequence active = GunAnimationHandler.INSTANCE.activeFirstPersonAction();
        if (active != null) {
            return new Sample(active.clipName(), active.timeSeconds());
        }

        Minecraft minecraft = Minecraft.getInstance();
        boolean using = minecraft.player != null
                && com.sgr792.gwo.client.input.ClientInputEventHandler.aimRequested()
                && minecraft.player.getMainHandItem().getItem() instanceof ContentWeaponItem;
        if (using && GunData.mode(stack) == FireMode.CHARGE) {
            return new Sample("charge_idle", worldSeconds());
        }
        if (using) {
            return new Sample("idle", worldSeconds());
        }
        return new Sample("idle", worldSeconds());
    }

    public static float worldSeconds() {
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        return gameTime / 20.0F;
    }

    /** Render-frame world time. Unlike {@link #worldSeconds()}, this advances between 20 Hz game ticks. */
    public static float worldSeconds(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        return interpolatedWorldSeconds(gameTime, partialTick);
    }

    static float interpolatedWorldSeconds(long gameTime, float partialTick) {
        return (gameTime + Math.clamp(partialTick, 0.0F, 1.0F)) / 20.0F;
    }

    /** Keep the absolute clock precise until the resident animation computes its local phase. */
    public static double residentWorldSeconds(float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        return preciseWorldSeconds(gameTime, partialTick);
    }

    static double preciseWorldSeconds(long gameTime, float partialTick) {
        return (gameTime + (double) Math.clamp(partialTick, 0.0F, 1.0F)) / 20.0;
    }

    public record Sample(String clipName, float timeSeconds) {}
}
