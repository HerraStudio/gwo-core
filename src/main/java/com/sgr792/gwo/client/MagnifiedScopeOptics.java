package com.sgr792.gwo.client;

import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Pure optical-axis math for GWO's model-driven magnified-scope pass. */
public final class MagnifiedScopeOptics {
    private MagnifiedScopeOptics() {}

    public static Aperture project(Matrix4f modelView, Matrix4f projection,
                                   List<GltfModelCache.NodeMesh> meshes) {
        if (modelView == null || projection == null || meshes == null || meshes.isEmpty()) return null;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (GltfModelCache.NodeMesh mesh : meshes) {
            for (GltfModelCache.Triangle triangle : mesh.triangles()) {
                Vector3f[] positions = {triangle.a().position(), triangle.b().position(), triangle.c().position()};
                for (Vector3f position : positions) {
                    Vector4f point = project(position, modelView, projection);
                    if (point == null) continue;
                    minX = Math.min(minX, point.x); maxX = Math.max(maxX, point.x);
                    minY = Math.min(minY, point.y); maxY = Math.max(maxY, point.y);
                }
            }
        }
        if (!Float.isFinite(minX) || !Float.isFinite(minY)) return null;
        return new Aperture((minX + maxX) * 0.5F, (minY + maxY) * 0.5F,
                Math.max(0.001F, (maxX - minX) * 0.5F),
                Math.max(0.001F, (maxY - minY) * 0.5F));
    }

    public static Aperture projectVertices(Matrix4f modelView, Matrix4f projection,
                                           List<Vector3f> vertices) {
        if (modelView == null || projection == null || vertices == null || vertices.isEmpty()) return null;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (Vector3f position : vertices) {
            Vector4f point = project(position, modelView, projection);
            if (point == null) continue;
            minX = Math.min(minX, point.x); maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y); maxY = Math.max(maxY, point.y);
        }
        if (!Float.isFinite(minX) || !Float.isFinite(minY)) return null;
        return new Aperture((minX + maxX) * 0.5F, (minY + maxY) * 0.5F,
                Math.max(0.001F, (maxX - minX) * 0.5F),
                Math.max(0.001F, (maxY - minY) * 0.5F));
    }

    /**
     * Builds the exit pupil seen through both physical lens planes.  The intersection is deliberately
     * conservative: if either lens no longer covers the camera axis the scope blacks out, matching a
     * real magnified optic instead of behaving like a flat HUD mask.
     */
    public static EyeBox eyeBox(Aperture front, Aperture rear, float start, float strength, float adsBlend) {
        if (front == null && rear == null) return null;
        if (front == null) front = rear;
        if (rear == null) rear = front;
        float minX = Math.max(front.centerX - front.radiusX, rear.centerX - rear.radiusX);
        float maxX = Math.min(front.centerX + front.radiusX, rear.centerX + rear.radiusX);
        float minY = Math.max(front.centerY - front.radiusY, rear.centerY - rear.radiusY);
        float maxY = Math.min(front.centerY + front.radiusY, rear.centerY + rear.radiusY);
        float radiusX = Math.max(0.001F, (maxX - minX) * 0.5F);
        float radiusY = Math.max(0.001F, (maxY - minY) * 0.5F);
        Aperture exitPupil = new Aperture((minX + maxX) * 0.5F, (minY + maxY) * 0.5F,
                radiusX, radiusY);

        float frontRadial = radialAtCamera(front);
        float rearRadial = radialAtCamera(rear);
        float centerDx = (front.centerX - rear.centerX) / Math.max(0.001F,
                Math.min(front.radiusX, rear.radiusX));
        float centerDy = (front.centerY - rear.centerY) / Math.max(0.001F,
                Math.min(front.radiusY, rear.radiusY));
        float separation = (float) Math.sqrt(centerDx * centerDx + centerDy * centerDy);
        float edge = Math.max(Math.max(frontRadial, rearRadial), separation);
        float safeStart = Math.clamp(start, 0.0F, 0.99F);
        float blackout = smoothstep(safeStart, 1.0F, edge);
        if (maxX <= minX || maxY <= minY) blackout = 1.0F;
        blackout = Math.clamp(blackout * Math.max(0.0F, strength) * Math.clamp(adsBlend, 0.0F, 1.0F),
                0.0F, 1.0F);
        float alignment = 1.0F - smoothstep(0.05F, 1.0F, edge);
        return new EyeBox(exitPupil, Math.clamp(alignment, 0.0F, 1.0F), blackout,
                rear.centerX - front.centerX, rear.centerY - front.centerY);
    }

    /**
     * Adds physical front/rear-lens parallax to the projected eye box. The screen-space apertures
     * still define the visible pupil shape, while a camera ray through both real lens planes
     * controls blackout. This makes weapon bob, recoil and angular misalignment produce scope
     * shadow without moving the aim-locked reticle.
     */
    public static EyeBox physicalEyeBox(Aperture projectedAperture, Aperture projectedPupil,
                                        Matrix4f modelView, List<Vector3f> frontLens,
                                        List<Vector3f> rearLens, float pupilScale,
                                        float start, float strength, float adsBlend) {
        if (projectedAperture == null || projectedPupil == null) return null;
        LensRay displacement = lensRay(modelView, frontLens, rearLens, pupilScale);
        return physicalEyeBox(projectedAperture,projectedPupil,displacement.x,displacement.y,displacement.maxOffsetSquared,start,strength,adsBlend);
    }

    public static EyeBox physicalEyeBox(Aperture projectedAperture,Aperture projectedPupil,
                                        float rayX,float rayY,float maxOffsetSquared,float start,float strength,float adsBlend) {
        if(projectedAperture==null||projectedPupil==null)return null;
        LensRay displacement=new LensRay(rayX,rayY,maxOffsetSquared);
        float rayOffset = (float) Math.sqrt(displacement.maxOffsetSquared);
        if (!Float.isFinite(rayOffset)) rayOffset = 1.0F;
        // The bright exit pupil moves inside the fixed ocular when the camera leaves the scope
        // axis. The rear lens alone owns its position; the more restrictive of both lenses
        // still controls blackout. Never switch the positional source when their magnitudes cross.
        float shiftX = Math.clamp(displacement.x, -1.5F, 1.5F) * projectedAperture.radiusX;
        float shiftY = Math.clamp(displacement.y, -1.5F, 1.5F) * projectedAperture.radiusY;
        Aperture dynamicPupil = translate(projectedPupil, shiftX, shiftY);
        float safeStart = Math.clamp(start, 0.0F, 0.99F);
        float physicalBlackout = smoothstep(safeStart, 1.0F, rayOffset)
                * Math.max(0.0F, strength) * Math.clamp(adsBlend, 0.0F, 1.0F);
        float physicalAlignment = 1.0F - smoothstep(0.05F, 1.0F, rayOffset);
        // Absolute screen position must not affect eye relief: the weapon's authored ADS
        // calibration can place the ocular away from (0,0). Only the physical camera/lens ray
        // controls alignment and blackout; the model stencil remains the outer silhouette.
        return new EyeBox(dynamicPupil, Math.clamp(physicalAlignment, 0.0F, 1.0F),
                Math.clamp(physicalBlackout, 0.0F, 1.0F), shiftX, shiftY);
    }

    /** Returns normalized camera-ray displacement across the physical front and rear lenses. */
    static float lensRayOffset(Matrix4f modelView, List<Vector3f> frontLens,
                               List<Vector3f> rearLens, float pupilScale) {
        return (float) Math.sqrt(lensRay(modelView, frontLens, rearLens, pupilScale).maxOffsetSquared);
    }

    /** Samples both lenses once: rear position and worst-case scalar obstruction. */
    private static LensRay lensRay(Matrix4f modelView, List<Vector3f> frontLens,
                                     List<Vector3f> rearLens, float pupilScale) {
        if (modelView == null || frontLens == null || frontLens.isEmpty()
                || rearLens == null || rearLens.isEmpty()) return LensRay.ALIGNED;
        List<Vector3f> frontView = transformPositions(modelView, frontLens);
        List<Vector3f> rearView = transformPositions(modelView, rearLens);
        Vector3f frontCenter = center(frontView);
        Vector3f rearCenter = center(rearView);
        Vector3f axis = new Vector3f(frontCenter).sub(rearCenter);
        if (axis.lengthSquared() < 1.0E-8F) return LensRay.ALIGNED;
        axis.normalize();
        Vector3f cameraForward = new Vector3f(0.0F, 0.0F, -1.0F);
        float denominator = cameraForward.dot(axis);
        if (!Float.isFinite(denominator) || Math.abs(denominator) < 1.0E-5F) {
            return LensRay.BLOCKED;
        }
        float scale = Math.clamp(pupilScale, 0.25F, 3.0F);
        Point frontOffset = rayDisplacementAtLens(frontCenter, frontView, axis, cameraForward,
                denominator, scale);
        Point rearOffset = rayDisplacementAtLens(rearCenter, rearView, axis, cameraForward,
                denominator, scale);
        return new LensRay(rearOffset.x, rearOffset.y,
                Math.max(lengthSquared(frontOffset), lengthSquared(rearOffset)));
    }

    private record LensRay(float x, float y, float maxOffsetSquared) {
        private static final LensRay ALIGNED = new LensRay(0, 0, 0);
        private static final LensRay BLOCKED = new LensRay(1, 0, 1);
    }

    private static Point rayDisplacementAtLens(Vector3f center, List<Vector3f> vertices,
                                               Vector3f axis, Vector3f cameraForward,
                                               float denominator, float scale) {
        float distance = center.dot(axis) / denominator;
        if (!Float.isFinite(distance) || distance <= 0.0F) return new Point(1.0F, 0.0F);
        Vector3f intersection = new Vector3f(cameraForward).mul(distance);
        Vector3f lateral = intersection.sub(center);
        lateral.fma(-lateral.dot(axis), axis);
        float radius = 0.0F;
        for (Vector3f vertex : vertices) {
            Vector3f radial = new Vector3f(vertex).sub(center);
            radial.fma(-radial.dot(axis), axis);
            radius = Math.max(radius, radial.length());
        }
        if (!Float.isFinite(radius) || radius < 1.0E-5F) return new Point(1.0F, 0.0F);
        float normalization = 1.0F / (radius * scale);
        return new Point(lateral.x * normalization, lateral.y * normalization);
    }

    private static float lengthSquared(Point point) {
        return point.x * point.x + point.y * point.y;
    }

    private static List<Vector3f> transformPositions(Matrix4f transform, List<Vector3f> positions) {
        return positions.stream()
                .map(position -> transform.transformPosition(new Vector3f(position)))
                .toList();
    }

    private static Vector3f center(List<Vector3f> positions) {
        Vector3f center = new Vector3f();
        for (Vector3f position : positions) center.add(position);
        return center.div(Math.max(1, positions.size()));
    }

    public static Aperture intersect(Aperture... apertures) {
        if (apertures == null || apertures.length == 0) return null;
        float minX = Float.NEGATIVE_INFINITY, minY = Float.NEGATIVE_INFINITY;
        float maxX = Float.POSITIVE_INFINITY, maxY = Float.POSITIVE_INFINITY;
        boolean found = false;
        for (Aperture aperture : apertures) {
            if (aperture == null) continue;
            found = true;
            minX = Math.max(minX, aperture.centerX - aperture.radiusX);
            maxX = Math.min(maxX, aperture.centerX + aperture.radiusX);
            minY = Math.max(minY, aperture.centerY - aperture.radiusY);
            maxY = Math.min(maxY, aperture.centerY + aperture.radiusY);
        }
        if (!found || maxX <= minX || maxY <= minY) return null;
        return new Aperture((minX + maxX) * 0.5F, (minY + maxY) * 0.5F,
                (maxX - minX) * 0.5F, (maxY - minY) * 0.5F);
    }

    public static EyeBox scaleBlackout(EyeBox eyeBox, float maximumAlpha) {
        if (eyeBox == null) return null;
        float maximum = Math.clamp(maximumAlpha, 0.0F, 1.0F);
        return new EyeBox(eyeBox.exitPupil, eyeBox.alignment,
                Math.clamp(eyeBox.blackoutAlpha * maximum, 0.0F, 1.0F),
                eyeBox.offsetX, eyeBox.offsetY);
    }

    /** A binary stencil must not reveal the complete world at the first blend frame. */
    public static EyeBox revealEyeBox(EyeBox eyeBox, float opticalBlend) {
        if (eyeBox == null) return null;
        float reveal = Float.isFinite(opticalBlend) ? Math.clamp(opticalBlend, 0.0F, 1.0F) : 0.0F;
        return new EyeBox(eyeBox.exitPupil, eyeBox.alignment,
                1.0F - reveal * (1.0F - eyeBox.blackoutAlpha), eyeBox.offsetX, eyeBox.offsetY);
    }

    /** Returns the camera aim ray in normalized screen coordinates. */
    public static Point aimLockedReticle() {
        return new Point(0.0F, 0.0F);
    }

    /** Projects the authored reticle node through the current weapon matrix, including Weapon Sway. */
    public static Point projectedReticle(Matrix4f modelView, Matrix4f reticleTransform,
                                         Matrix4f projection) {
        if (modelView == null || reticleTransform == null || projection == null) return null;
        Vector4f projected = project(reticleTransform.getTranslation(new Vector3f()), modelView, projection);
        return projected == null ? null : new Point(projected.x, projected.y);
    }

    /** Adds virtual-depth parallax without borrowing eye-box displacement or retaining frame history. */
    public static Point parallaxReticle(Matrix4f modelView, Matrix4f reticleTransform,
                                        Matrix4f projection, float virtualDepth, float strength) {
        Point authored = projectedReticle(modelView, reticleTransform, projection);
        if (authored == null || !Float.isFinite(strength) || strength <= 0.0F
                || !Float.isFinite(virtualDepth) || virtualDepth <= 0.0F) return authored;
        Matrix4f optical = new Matrix4f(modelView).mul(reticleTransform);
        Vector3f axis = optical.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
        float lengthSquared = axis.lengthSquared();
        if (!Float.isFinite(lengthSquared) || lengthSquared < 1.0E-8F) return authored;
        axis.normalize();
        // A folded or rear-facing optic must not project its virtual point behind the eye.
        if (axis.z >= -1.0E-4F) return authored;
        float distance = Math.max(64.0F, Math.min(virtualDepth, 64.0F) * 1024.0F);
        Vector3f position = optical.getTranslation(new Vector3f()).fma(distance, axis);
        Vector4f clip = new Vector4f(position, 1.0F).mul(projection);
        if (!Float.isFinite(clip.w) || clip.w <= 1.0E-6F) return authored;
        clip.div(clip.w);
        if (!Float.isFinite(clip.x) || !Float.isFinite(clip.y)) return authored;
        float blend = Math.clamp(strength, 0.0F, 1.0F);
        return new Point(authored.x + (clip.x - authored.x) * blend,
                authored.y + (clip.y - authored.y) * blend);
    }

    /** Extracts only the animated optic's screen-space roll; translation never affects it. */
    public static float reticleRoll(Matrix4f modelView, Matrix4f reticleTransform,
                                    Matrix4f projection) {
        if (modelView == null || reticleTransform == null || projection == null) return 0.0F;
        Matrix4f optical = new Matrix4f(modelView).mul(reticleTransform);
        Vector3f localY = optical.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f localZ = optical.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));
        // An optic looking down its local X axis has BOTH Y and Z visible on screen.
        // Comparing their projected lengths makes tiny sway alternate between up and right.
        // Resolve the exported rig's up axis by its vertical alignment, not visibility.
        Vector3f up = screenVerticalAlignment(localY) >= screenVerticalAlignment(localZ) ? localY : localZ;
        // The overlay rotates UVs in pixel space, not NDC. For the perspective camera,
        // m00 * viewportWidth == m11 * viewportHeight: the aspect ratio cancels out.
        // Using the unequal NDC scales here changed both roll and axis selection on resize.
        float screenX = up.x;
        float screenY = up.y;
        if (!Float.isFinite(screenX) || !Float.isFinite(screenY)
                || screenX * screenX + screenY * screenY < 1.0E-8F) return 0.0F;
        // A static rig conversion can reverse the selected basis. Keep screen-up positive
        // so that this basis sign is not mistaken for a half-turn of the weapon.
        if (screenY < 0.0F) { screenX = -screenX; screenY = -screenY; }
        return (float) Math.atan2(-screenX, screenY);
    }

    private static float screenVerticalAlignment(Vector3f axis) {
        float lengthSquared = axis.lengthSquared();
        return Float.isFinite(lengthSquared) && lengthSquared > 1.0E-8F
                ? axis.y * axis.y / lengthSquared : 0.0F;
    }

    public static float adsBlend(float progress, float start, float end) {
        return smoothstep(Math.clamp(start, 0.0F, 1.0F), Math.clamp(Math.max(start + 0.001F, end), 0.0F, 1.0F),
                progress);
    }

    /** Cross-fades physical glass out as the magnified optical image takes over the ocular. */
    public static float physicalLensAlpha(float progress, float start, float end) {
        return 1.0F - adsBlend(progress, start, end);
    }

    /** Direct first-person particles fade out as magnified optics take over the ocular. */
    public static float directFxVisibility(float progress, float start, float end) {
        return 1.0F - adsBlend(progress, start, end);
    }

    public static float reticleAlpha(float progress, float start, float end, EyeBox eyeBox) {
        float visible = adsBlend(progress, start, end);
        if (eyeBox != null) visible *= eyeBox.alignment * (1.0F - eyeBox.blackoutAlpha);
        return Math.clamp(visible, 0.0F, 1.0F);
    }

    // At 1080p the legacy GUI scale 2 drew a 16-pixel diameter at reticle_scale 1.
    static float fixedReticleDiameterPixels(float viewportHeight, float scale) {
        return Math.max(1.0F, 16.0F * scale * viewportHeight / 1080.0F);
    }

    /**
     * Converts content reticle scale into screen pixels. Flip-to-side magnifiers reuse the
     * holographic sight's projected reticle, so its apparent size must stay identical before
     * and after magnification. Ordinary scopes keep the authored aperture-relative behavior.
     */
    public static float reticleHalfPixels(Aperture aperture, float viewportWidth, float viewportHeight,
                                          float scale, boolean fixedScreenSize, float ignoredGuiScale) {
        float safeScale = Math.clamp(scale, 0.05F, 8.0F);
        if (fixedScreenSize) return fixedReticleDiameterPixels(viewportHeight, safeScale) * 0.5F;
        if (aperture == null) return 4.0F * safeScale;
        float width = Math.max(1.0F, viewportWidth);
        float height = Math.max(1.0F, viewportHeight);
        float pupilPixels = Math.max(1.0F, Math.min(aperture.radiusX() * width * 0.5F,
                aperture.radiusY() * height * 0.5F));
        return pupilPixels * safeScale;
    }

    /**
     * Maps a local reticle coordinate into the content-authored texture crop. Coordinates are
     * deliberately not clamped: scope stencil vertices lie outside the small reticle quad and
     * must keep their affine UV spacing instead of stretching the crop over the whole lens.
     */
    public static float reticleTextureCoordinate(float local, int textureSize,
                                                 int cropOffset, int cropSize,
                                                 boolean useAuthoredCrop) {
        float safeLocal = Float.isFinite(local) ? local : 0.5F;
        if (!useAuthoredCrop) return safeLocal;
        int safeTextureSize = Math.max(1, textureSize);
        int safeOffset = Math.clamp(cropOffset, 0, safeTextureSize - 1);
        int safeCropSize = Math.clamp(cropSize, 1, safeTextureSize - safeOffset);
        return (safeOffset + safeLocal * safeCropSize) / safeTextureSize;
    }

    public static float reflectionAlpha(float baseAlpha, float adsBlend, EyeBox eyeBox, float grazingStrength) {
        float alignment = eyeBox == null ? 1.0F : eyeBox.alignment;
        float grazing = 0.25F + Math.max(0.0F, grazingStrength) * (1.0F - alignment);
        return Math.clamp(baseAlpha * adsBlend * grazing, 0.0F, 1.0F);
    }

    public static Aperture translate(Aperture aperture, float offsetX, float offsetY) {
        if (aperture == null) return null;
        return new Aperture(aperture.centerX + offsetX, aperture.centerY + offsetY,
                aperture.radiusX, aperture.radiusY);
    }

    /** Builds the camera-side exit pupil. It stays at screen center while the model aperture moves. */
    public static Aperture screenCenteredPupil(Aperture aperture, float scale) {
        if (aperture == null) return null;
        float safeScale = Math.clamp(scale, 0.25F, 3.0F);
        return new Aperture(0.0F, 0.0F,
                aperture.radiusX * safeScale, aperture.radiusY * safeScale);
    }

    /** Scales an aperture around its projected center without changing animated lens motion. */
    public static Aperture scale(Aperture aperture, float scale) {
        if (aperture == null) return null;
        float safeScale = Math.clamp(scale, 0.25F, 4.0F);
        return new Aperture(aperture.centerX, aperture.centerY,
                aperture.radiusX * safeScale, aperture.radiusY * safeScale);
    }

    public static boolean intersectsViewport(Aperture aperture, float margin) {
        if (aperture == null) return false;
        float safeMargin = Math.max(0.0F, margin);
        return aperture.centerX + aperture.radiusX >= -1.0F - safeMargin
                && aperture.centerX - aperture.radiusX <= 1.0F + safeMargin
                && aperture.centerY + aperture.radiusY >= -1.0F - safeMargin
                && aperture.centerY - aperture.radiusY <= 1.0F + safeMargin;
    }

    private static float radialAtCamera(Aperture aperture) {
        float dx = aperture.centerX / Math.max(0.001F, aperture.radiusX);
        float dy = aperture.centerY / Math.max(0.001F, aperture.radiusY);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static float smoothstep(float start, float end, float value) {
        float t = Math.clamp((value - start) / Math.max(0.001F, end - start), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    static Vector4f project(Vector3f position, Matrix4f modelView, Matrix4f projection) {
        Vector4f clip = new Vector4f(position, 1.0F).mul(modelView).mul(projection);
        if (!Float.isFinite(clip.w) || Math.abs(clip.w) < 1.0E-6F) return null;
        clip.div(clip.w);
        return Float.isFinite(clip.x) && Float.isFinite(clip.y) ? clip : null;
    }

    public record Aperture(float centerX, float centerY, float radiusX, float radiusY) {}
    public record EyeBox(Aperture exitPupil, float alignment, float blackoutAlpha,
                         float offsetX, float offsetY) {}
    public record Point(float x, float y) {}
}
