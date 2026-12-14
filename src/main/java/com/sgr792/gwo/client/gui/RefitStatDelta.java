package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.modular.GunProperties;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

final class RefitStatDelta {
    private RefitStatDelta() {
    }

    static Values compare(GunDefinition definition, List<ModuleTree.Unit> baseline, List<ModuleTree.Unit> preview) {
        if (definition == null) return Values.ZERO;
        CompoundTag base = GunProperties.recalculate(definition, ModuleTree.write(baseline == null ? List.of() : baseline));
        CompoundTag next = GunProperties.recalculate(definition, ModuleTree.write(preview == null ? List.of() : preview));
        return new Values(
                next.getFloat("damage") - base.getFloat("damage"),
                0.0F,
                next.getFloat("range") - base.getFloat("range"),
                next.getFloat("inaccuracy_aim") - base.getFloat("inaccuracy_aim"),
                next.getFloat("inaccuracy_stand") - base.getFloat("inaccuracy_stand"),
                next.getFloat("recoil_control") - base.getFloat("recoil_control"),
                mobility(next) - mobility(base),
                next.getFloat("aiming_speed") - base.getFloat("aiming_speed"));
    }

    static float mobility(CompoundTag properties) {
        if (properties == null) return 0.0F;
        return properties.getFloat("agility") / Math.max(0.1F, properties.getFloat("weight"));
    }

    record Values(float power, float rpm, float range,
                  float aimAccuracy, float hipAccuracy,
                  float recoil, float mobility, float handling) {
        static final Values ZERO = new Values(0, 0, 0, 0, 0, 0, 0, 0);

        float byId(String id) {
            return switch (id) {
                case "power" -> this.power;
                case "rpm" -> this.rpm;
                case "range" -> this.range;
                case "aim_accuracy" -> this.aimAccuracy;
                case "hip_accuracy" -> this.hipAccuracy;
                case "recoil" -> this.recoil;
                case "mobility" -> this.mobility;
                case "handling" -> this.handling;
                default -> 0.0F;
            };
        }
    }
}
