package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.content.GunDefinition;

import java.util.List;

public final class ReloadPhaseRuleExecutor {
    private ReloadPhaseRuleExecutor() {
    }

    public static void execute(List<GunDefinition.AnimationCommand> commands,
                               GunDefinition.ReloadBones reloadBones) {
        if (commands == null || commands.isEmpty()) return;
        for (GunDefinition.AnimationCommand command : commands) {
            switch (command.type()) {
                case "hide_bone" -> hide(command, reloadBones);
                case "show_bone" -> show(command, reloadBones);
                case "hide_prefix" -> command.args().stream()
                        .map(arg -> resolve(arg, reloadBones))
                        .forEach(RuntimeBoneVisibility::hidePrefix);
                case "show_prefix" -> command.args().stream()
                        .map(arg -> resolve(arg, reloadBones))
                        .forEach(RuntimeBoneVisibility::showPrefix);
                default -> {
                }
            }
        }
    }

    private static void hide(GunDefinition.AnimationCommand command, GunDefinition.ReloadBones reloadBones) {
        if (command.bone() != null) {
            RuntimeBoneVisibility.hide(resolve(command.bone(), reloadBones));
        }
        command.args().stream()
                .map(arg -> resolve(arg, reloadBones))
                .forEach(RuntimeBoneVisibility::hide);
    }

    private static void show(GunDefinition.AnimationCommand command, GunDefinition.ReloadBones reloadBones) {
        if (command.bone() != null) {
            RuntimeBoneVisibility.show(resolve(command.bone(), reloadBones));
        }
        command.args().stream()
                .map(arg -> resolve(arg, reloadBones))
                .forEach(RuntimeBoneVisibility::show);
    }

    private static String resolve(String bone, GunDefinition.ReloadBones reloadBones) {
        if (bone == null || reloadBones == null || !bone.startsWith("$")) {
            return bone;
        }
        return switch (bone.substring(1)) {
            case "magazine_in_gun" -> reloadBones.magazineInGun();
            case "magazine_hand_old" -> reloadBones.magazineHandOld();
            case "magazine_hand_new" -> reloadBones.magazineHandNew();
            default -> bone;
        };
    }
}
