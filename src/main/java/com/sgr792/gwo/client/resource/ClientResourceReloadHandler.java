package com.sgr792.gwo.client.resource;

import com.sgr792.gwo.client.GltfGunRenderer;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.animation.GunAnimationSetCache;
import com.sgr792.gwo.client.animation.RuntimeBoneVisibility;
import com.sgr792.gwo.client.arm.BufferedPlayerArmModel;
import com.sgr792.gwo.client.arm.IndependentArmHandlerModel;
import com.sgr792.gwo.client.camera.ScopeFovTransition;
import com.sgr792.gwo.client.hud.HudWeaponIconRenderer;
import com.sgr792.gwo.client.render.ammo.AmmoCartridgeBatchModel;
import com.sgr792.gwo.client.render.charm.CharmPhysicsManager;
import com.sgr792.gwo.client.render.entity.FirstPersonTracerSnapshotManager;
import com.sgr792.gwo.client.render.entity.ProjectileModelRenderer;
import com.sgr792.gwo.client.render.fx.BulletDecalManager;
import com.sgr792.gwo.client.render.fx.muzzleFlash.ThirdPersonMuzzleFlashRenderer;
import com.sgr792.gwo.client.render.gpu.BufferedGltfModelRenderer;
import com.sgr792.gwo.client.render.gpu.GwoFirstPersonDirectRenderer;
import com.sgr792.gwo.client.render.warmup.GwoRenderWarmup;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.client.runtime.RuntimeGunClient;
import com.sgr792.gwo.client.runtime.ResetReason;
import com.sgr792.gwo.client.sight.HybridSightAnimator;
import com.sgr792.gwo.client.thirdperson.ThirdPersonGunPoseStates;
import com.sgr792.gwo.client.thirdperson.ThirdPersonPlayerArmPoseApplier;
import java.util.Objects;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Clears every client cache that can retain data from a previous content generation. */
public final class ClientResourceReloadHandler {
    private ClientResourceReloadHandler() {
    }

    public static void register(RegisterClientReloadListenersEvent event,
                                ScopeFovTransition hybridScopeFov,
                                Runnable markManifestDirty) {
        Objects.requireNonNull(hybridScopeFov, "hybridScopeFov");
        Objects.requireNonNull(markManifestDirty, "markManifestDirty");
        event.registerReloadListener((ResourceManagerReloadListener) resourceManager -> {
            com.sgr792.gwo.content.ExternalContentPacks.invalidateResourceCaches();
            ClientResourceStatusEvents.resetNotices();
            RuntimeGunClient.INSTANCE.reset(ResetReason.CONTENT_RELOAD);
            GltfGunRenderer.clearFirstPersonPoseFrame();
            com.sgr792.gwo.client.armor.ClientArmorPlateController.reload();
            RuntimeBonePoseCache.clear();
            com.sgr792.gwo.client.thirdperson.ThirdPersonAnimationLod.clear();
            BufferedGltfModelRenderer.clearOnRenderThread();
            GwoFirstPersonDirectRenderer.clearOnRenderThread();
            AmmoCartridgeBatchModel.clear();
            CharmPhysicsManager.clear();
            com.sgr792.gwo.client.render.charm.PlayerAvatarRenderer.clearNativeText();
            GltfModelCache.clear();
            com.sgr792.gwo.client.FirstPersonShellRenderer.clear();
            com.sgr792.gwo.client.render.fx.bulletshell.BulletShellModel.clear();
            com.sgr792.gwo.client.render.charm.PlayerAvatarSkinCache.clear();
            GunAnimationSetCache.clear();
            BufferedPlayerArmModel.clear();
            IndependentArmHandlerModel.clear();
            ThirdPersonGunPoseStates.clear();
            ThirdPersonPlayerArmPoseApplier.clear();
            ThirdPersonMuzzleFlashRenderer.clear();
            com.sgr792.gwo.client.render.WorkbenchRenderer.reloadEmissive(resourceManager);
            FirstPersonTracerSnapshotManager.clear();
            ProjectileModelRenderer.clear();
            BulletDecalManager.clear();
            ClientModuleTreeCache.clear();
            RuntimeBoneVisibility.clear();
            HybridSightAnimator.clear();
            hybridScopeFov.clear();
            HudWeaponIconRenderer.clear();
            GwoRenderWarmup.resourceReloaded();
            markManifestDirty.run();
        });
    }
}
