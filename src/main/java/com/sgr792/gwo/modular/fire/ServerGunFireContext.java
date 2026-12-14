package com.sgr792.gwo.modular.fire;

import net.minecraft.world.phys.Vec3;

public record ServerGunFireContext(int chargeTicks, boolean aiming, float aimingProgress,
                                   float gunKickPitch, float gunKickYaw,
                                   Vec3 aimDirection, long fireEventId) {
    public static final ServerGunFireContext EMPTY =
            new ServerGunFireContext(0, false, 0.0F, 0.0F, 0.0F, null, 0L);
}
