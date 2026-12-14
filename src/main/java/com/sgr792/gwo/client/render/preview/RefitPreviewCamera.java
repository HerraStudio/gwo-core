package com.sgr792.gwo.client.render.preview;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.RenderGraphMarkerResolver;
import com.sgr792.gwo.content.RefitCameraSettings;
import com.sgr792.gwo.modular.ModuleTree;
import java.util.List;
import java.util.Locale;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A view transform scoped to the refit preview; never changes the GUI projection or framebuffer. */
public final class RefitPreviewCamera {
    private static final Matrix4f IDENTITY = new Matrix4f();
    private final RefitCameraTransition transition = new RefitCameraTransition();
    private final Matrix4f outer = new Matrix4f(), outerInverse = new Matrix4f();
    private List<ModuleTree.Unit> units = List.of();
    private String slot = "", resolvedSlot;
    private Object resolvedObject;
    private List<ModuleTree.Unit> resolvedUnits;

    public void begin(PoseStack poseStack, String selectedSlot, List<ModuleTree.Unit> previewUnits) {
        outer.set(poseStack.last().pose());
        outer.invert(outerInverse);
        slot = selectedSlot.toLowerCase(Locale.ROOT);
        units = previewUnits;
    }

    public void apply(GunRenderContext context) {
        PoseStack pose = context.poseStack();
        Matrix4f model = new Matrix4f(outerInverse).mul(pose.last().pose());
        long now = System.nanoTime();
        if (!slot.equals(resolvedSlot) || resolvedObject != context.renderObject() || resolvedUnits != units) {
            resolve(context, model, now);
            resolvedSlot = slot;
            resolvedObject = context.renderObject();
            resolvedUnits = units;
        }
        Matrix4f camera = transition.sample(now);
        if (camera.equals(IDENTITY, 1.0E-6F)) return;
        Matrix4f result = new Matrix4f(outer).mul(camera).mul(model);
        Matrix4f delta = new Matrix4f(outer).mul(camera).mul(outerInverse);
        // Match PoseStack's uniform-scale normal handling: zoom must not darken the material.
        pose.last().normal().mulLocal(delta.normal(new Matrix3f()).scale(camera.getScale(new Vector3f()).x));
        pose.last().pose().set(result);
    }

    private void resolve(GunRenderContext context, Matrix4f model, long now) {
        var display = context.definition().modifyScreenTransform();
        RefitCameraSettings settings = display == null ? RefitCameraSettings.DEFAULT : display.previewCamera();
        String anchorSlot = "ammo".equals(slot) ? "magazine" : slot;
        ModuleTree.Unit selected = units.stream().filter(unit -> anchorSlot.equals(unit.slotName())).findFirst().orElse(null);
        String moduleId = selected == null ? "" : selected.moduleId();
        var preset = settings.resolve(context.definition().creativeCategory(), slot, moduleId);
        String anchor = preset.anchorNode();
        if (anchor.isBlank() && selected != null && selected.anchorNode() != null) anchor = selected.anchorNode();
        if (anchor.isBlank() && selected != null && context.definition().moduleTree() != null) {
            var module = context.definition().moduleTree().modules().get(selected.moduleId());
            if (module != null && module.anchorNode() != null) anchor = module.anchorNode();
        }
        if (anchor.isBlank() && context.definition().moduleTree() != null) {
            var anchors = context.definition().moduleTree().modules().values().stream()
                    .filter(module -> anchorSlot.equals(module.slot()))
                    .map(module -> module.anchorNode()).filter(node -> node != null && !node.isBlank())
                    .distinct().sorted().toList();
            // Empty slots can still have a common attachment anchor. Ambiguous ones need an override.
            anchor = anchors.size() == 1 ? anchors.getFirst() : "";
        }
        var marker = slot.isBlank() ? null : !preset.anchorNode().isBlank() && selected != null
                ? RenderGraphMarkerResolver.resolveModuleFirst(context.firstPersonGunContext(), context.poseSampler(),
                        anchor, selected.nodeId(), true)
                : RenderGraphMarkerResolver.resolve(context.firstPersonGunContext(), context.poseSampler(), anchor,
                        selected == null ? null : selected.parentId(), true);
        CameraTarget target = target(model, marker == null ? null : marker.matrix(), preset);
        transition.target(target.position(), target.rotation(), target.zoom(), now, settings.transitionMs());
    }

    static CameraTarget target(Matrix4f model, Matrix4f marker, RefitCameraSettings.Preset preset) {
        // Missing anchors retain the overview, rather than focusing an unrelated part at the origin.
        if (marker == null) return new CameraTarget(new Vector3f(), new Quaternionf(), 1);
        Matrix4f anchorInPreview = new Matrix4f(model).mul(marker);
        Vector3f center = anchorInPreview.getTranslation(new Vector3f());
        Quaternionf rotation = new Quaternionf().rotationXYZ((float) Math.toRadians(preset.pitch()),
                (float) Math.toRadians(preset.yaw()), (float) Math.toRadians(preset.roll()));
        if (preset.followNodeRotation()) {
            rotation.mul(anchorInPreview.getUnnormalizedRotation(new Quaternionf()).normalize().conjugate());
        }
        Vector3f position = rotation.transform(center.mul(-preset.zoom()))
                .add(preset.offsetX(), preset.offsetY(), preset.offsetZ());
        return new CameraTarget(position, rotation, preset.zoom());
    }

    record CameraTarget(Vector3f position, Quaternionf rotation, float zoom) {}
}
