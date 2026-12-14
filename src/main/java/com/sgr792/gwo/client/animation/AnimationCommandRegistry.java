package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.client.runtime.RuntimeGunTasks;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

public final class AnimationCommandRegistry {
    private static final Map<String, BiConsumer<Context, GunDefinition.AnimationCommand>> COMMANDS = new HashMap<>();

    static {
        // Explicit pack opt-in: long authored foley must stop when a new action replaces it.
        register("stop_animation_sounds", (context, command) ->
                com.sgr792.gwo.client.sound.GwoClientSoundManager.stopAnimationSounds());
        register("hide_bone", AnimationCommandRegistry::hideBones);
        register("show_bone", AnimationCommandRegistry::showBones);
        register("hide_prefix", (context, command) -> context.forEachArg(command, RuntimeBoneVisibility::hidePrefix));
        register("show_prefix", (context, command) -> context.forEachArg(command, RuntimeBoneVisibility::showPrefix));
        register("arm_pose", AnimationCommandRegistry::armPose);
        register("c_left_arm", (context, command) -> RuntimeArmPoseOverride.set(
                context.arg(command, 0), null, context.floatArg(command, 1, command.blendTicks()),
                context.floatArg(command, 2, command.duration())));
        register("c_right_arm", (context, command) -> RuntimeArmPoseOverride.set(
                null, context.arg(command, 0), context.floatArg(command, 1, command.blendTicks()),
                context.floatArg(command, 2, command.duration())));
        register("mask_mag_ammo", AnimationCommandRegistry::maskMagAmmo);
        register("magazine_role", (context, command) ->
                com.sgr792.gwo.client.runtime.ReloadMagazineVisual.assign(
                        RuntimeGunClient.INSTANCE.tasks().variables(), context.bone(command),
                        context.arg(command, 0, "new")));
        register("show_mag_ammo_left", AnimationCommandRegistry::showMagAmmoLeft);
        register("ads_pose_limit", (context, command) -> RuntimeGunState.setAdsPoseLimit(context.floatArg(command, 0, 1.0F)));
        register("exit_ads", (context, command) -> RuntimeGunState.exitAds());
        // Keep legacy commands loadable without action-bar notifications.
        register("show_msg", (context, command) -> {});
    }

    private AnimationCommandRegistry() {
    }

    public static void register(String type, BiConsumer<Context, GunDefinition.AnimationCommand> handler) {
        if (type != null && !type.isBlank() && handler != null) {
            COMMANDS.put(type, handler);
        }
    }

    public static boolean dispatch(Context context, GunDefinition.AnimationCommand command) {
        BiConsumer<Context, GunDefinition.AnimationCommand> handler = COMMANDS.get(command.type());
        if (handler == null) return false;
        handler.accept(context, command);
        return true;
    }

    private static void armPose(Context context, GunDefinition.AnimationCommand command) {
        RuntimeArmPoseOverride.set(
                command.leftHolderBone() != null ? command.leftHolderBone() : context.arg(command, 0),
                command.rightHolderBone() != null ? command.rightHolderBone() : context.arg(command, 1),
                command.args().size() >= 3 ? context.floatArg(command, 2, command.blendTicks()) : command.blendTicks(),
                command.duration());
    }

    private static void hideBones(Context context, GunDefinition.AnimationCommand command) {
        if (command.bone() != null) {
            RuntimeBoneVisibility.hide(command.bone());
        }
        context.forEachArg(command, RuntimeBoneVisibility::hide);
    }

    private static void showBones(Context context, GunDefinition.AnimationCommand command) {
        if (command.bone() != null) {
            RuntimeBoneVisibility.show(command.bone());
        }
        context.forEachArg(command, RuntimeBoneVisibility::show);
    }

    private static void maskMagAmmo(Context context, GunDefinition.AnimationCommand command) {
        RuntimeGunClient.INSTANCE.tasks().variables().copyInt(
                RuntimeGunTasks.MASK_MAG_AMMO, RuntimeGunTasks.ACTIVE_MASK_MAG_AMMO);
    }

    private static void showMagAmmoLeft(Context context, GunDefinition.AnimationCommand command) {
        RuntimeGunClient.INSTANCE.tasks().variables().remove(RuntimeGunTasks.ACTIVE_MASK_MAG_AMMO);
    }

    public record Context() {
        public String bone(GunDefinition.AnimationCommand command) {
            return command.bone() != null ? command.bone() : arg(command, 0);
        }

        public String arg(GunDefinition.AnimationCommand command, int index) {
            return arg(command, index, null);
        }

        public String arg(GunDefinition.AnimationCommand command, int index, String fallback) {
            return index >= 0 && index < command.args().size() ? command.args().get(index) : fallback;
        }

        public float floatArg(GunDefinition.AnimationCommand command, int index, float fallback) {
            String value = arg(command, index);
            if (value == null || value.isBlank()) return fallback;
            try {
                return Float.parseFloat(value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }

        public void forEachArg(GunDefinition.AnimationCommand command, java.util.function.Consumer<String> consumer) {
            for (String arg : command.args()) {
                if (arg != null && !arg.isBlank()) {
                    consumer.accept(arg);
                }
            }
        }
    }
}
