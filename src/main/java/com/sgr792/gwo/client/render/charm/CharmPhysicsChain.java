package com.sgr792.gwo.client.render.charm;

import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Fixed-step Verlet/PBD chain. Positions live in a stable render or world space. */
final class CharmPhysicsChain {
    private static final float EPSILON = 1.0E-6F;
    private static final float GRAVITY_UNITS = 5.0F;

    private final CharmPhysicsSettings settings;
    private final List<String> boneNames;
    private final Matrix4f[] bindGlobals;
    private final Vector3f[] bindPoints;
    private final Vector3f[] positions;
    private final Vector3f[] previous;
    private final Vector3f[] renderPrevious;
    private final Vector3f[] targetBindPoints;
    private final float[] lengths;
    private final float[] bendLengths;
    private final float[] inverseMasses;
    private final float[] distanceLambdas;
    private final float[] bendLambdas;
    private final Vector3f[] collisionCorrections;
    private final Vector3f previousRoot = new Vector3f();
    private final Quaternionf previousRotation = new Quaternionf();
    private final Matrix4f colliderDriver = new Matrix4f();
    private final Matrix4f inverseColliderDriver = new Matrix4f();
    private final Matrix4f colliderMotion = new Matrix4f();
    private final Matrix4f inverseColliderMotion = new Matrix4f();
    private boolean initialized;

    CharmPhysicsChain(CharmPhysicsSettings settings, List<String> boneNames, List<Matrix4f> bindGlobals) {
        if (boneNames == null || bindGlobals == null || bindGlobals.size() != boneNames.size() + 1) {
            throw new IllegalArgumentException("Charm chain requires one root bind matrix plus one per dynamic bone");
        }
        this.settings = settings;
        this.boneNames = List.copyOf(boneNames);
        this.bindGlobals = bindGlobals.stream().map(Matrix4f::new).toArray(Matrix4f[]::new);
        this.bindPoints = new Vector3f[this.bindGlobals.length];
        this.positions = new Vector3f[this.bindGlobals.length];
        this.previous = new Vector3f[this.bindGlobals.length];
        this.renderPrevious = new Vector3f[this.bindGlobals.length];
        this.targetBindPoints = new Vector3f[this.bindGlobals.length];
        this.lengths = new float[this.bindGlobals.length - 1];
        this.bendLengths = new float[Math.max(0, this.bindGlobals.length - 2)];
        this.inverseMasses = new float[this.bindGlobals.length];
        this.distanceLambdas = new float[this.lengths.length];
        this.bendLambdas = new float[this.bendLengths.length];
        this.collisionCorrections = new Vector3f[this.bindGlobals.length];
        for (int i = 0; i < this.bindGlobals.length; i++) {
            bindPoints[i] = this.bindGlobals[i].getTranslation(new Vector3f());
            positions[i] = new Vector3f();
            previous[i] = new Vector3f();
            renderPrevious[i] = new Vector3f();
            targetBindPoints[i] = new Vector3f();
            collisionCorrections[i] = new Vector3f();
            inverseMasses[i] = i == 0 ? 0.0F : 1.0F;
            if (i > 0 && bindPoints[i].distance(bindPoints[i - 1]) <= EPSILON) {
                throw new IllegalArgumentException("Charm chain contains a zero-length segment at " + boneNames.get(i - 1));
            }
        }
        // A glTF child node inherits its translation from the parent before its own rotation is
        // applied. Keep the first bone origin on that authored attachment point; its outgoing
        // segment still supplies a fully dynamic rotation for the visible buckle/link.
        if (this.inverseMasses.length > 2) inverseMasses[1] = 0.0F;
        inverseMasses[inverseMasses.length - 1] = 1.0F / settings.terminalMass();
        for (int i = 0; i < bendLengths.length; i++) {
            bendLengths[i] = bindPoints[i].distance(bindPoints[i + 2]);
        }
    }

    void reset(Matrix4f driver) {
        reset(driver, new Matrix4f());
    }

    void reset(Matrix4f driver, Matrix4f collisionMotion) {
        transformBindPoints(driver);
        for (int i = 0; i < positions.length; i++) {
            positions[i].set(targetBindPoints[i]);
            previous[i].set(targetBindPoints[i]);
            renderPrevious[i].set(targetBindPoints[i]);
        }
        previousRoot.set(targetBindPoints[0]);
        driver.getUnnormalizedRotation(previousRotation).normalize();
        updateColliderDriver(driver);
        updateColliderMotion(collisionMotion);
        initialized = true;
    }

    boolean requiresReset(Matrix4f driver) {
        if (!initialized) return true;
        Vector3f root = driver.transformPosition(new Vector3f(bindPoints[0]));
        return !finite(root) || root.distance(previousRoot) > settings.resetDistance();
    }

    void beginDriverFrame(Matrix4f driver) {
        beginDriverFrame(driver, new Matrix4f());
    }

    void beginDriverFrame(Matrix4f driver, Matrix4f collisionMotion) {
        if (!initialized) {
            reset(driver);
            return;
        }
        transformBindPoints(driver);
        Vector3f nextRoot = targetBindPoints[0];
        Vector3f rootDelta = new Vector3f(nextRoot).sub(previousRoot);
        float linearFollow = 1.0F - settings.linearInertia();
        Quaternionf nextRotation = driver.getUnnormalizedRotation(new Quaternionf()).normalize();
        Quaternionf deltaRotation = new Quaternionf(nextRotation)
                .mul(new Quaternionf(previousRotation).conjugate()).normalize();
        float angularFollow = 1.0F - settings.angularInertia();
        for (int i = firstMovablePoint(); i < positions.length; i++) {
            positions[i].fma(linearFollow, rootDelta);
            previous[i].fma(linearFollow, rootDelta);
            renderPrevious[i].fma(linearFollow, rootDelta);
            if (angularFollow > EPSILON) {
                followRotation(positions[i], previousRoot, nextRoot, deltaRotation, angularFollow);
                followRotation(previous[i], previousRoot, nextRoot, deltaRotation, angularFollow);
                followRotation(renderPrevious[i], previousRoot, nextRoot, deltaRotation, angularFollow);
            }
        }
        positions[0].set(nextRoot);
        previous[0].set(nextRoot);
        renderPrevious[0].set(nextRoot);
        pinFirstBoneOrigin();
        previousRoot.set(nextRoot);
        previousRotation.set(nextRotation);
        updateColliderDriver(driver);
        updateColliderMotion(collisionMotion);
    }

    void step(float seconds, int iterations) {
        if (!initialized || seconds <= 0.0F) return;
        for (int i = 0; i < positions.length; i++) {
            renderPrevious[i].set(positions[i]);
            collisionCorrections[i].zero();
        }
        Arrays.fill(distanceLambdas, 0.0F);
        Arrays.fill(bendLambdas, 0.0F);
        float damping = 1.0F - settings.velocityDamping();
        float gravityStep = -GRAVITY_UNITS * settings.gravity() * seconds * seconds;
        for (int i = firstMovablePoint(); i < positions.length; i++) {
            Vector3f current = new Vector3f(positions[i]);
            positions[i].add(new Vector3f(positions[i]).sub(previous[i]).mul(damping));
            positions[i].y += gravityStep;
            previous[i].set(current);
        }
        pinAnchors();
        for (int iteration = 0; iteration < Math.max(1, iterations); iteration++) {
            satisfyDistances(seconds);
            satisfyBends(seconds);
            limitRootCone();
            resolveCollisions();
            pinAnchors();
        }
        applyCollisionVelocityResponse();
    }

    Map<String, Matrix4f> globals(Matrix4f driver) {
        return globals(driver, 1.0F);
    }

    Map<String, Matrix4f> globals(Matrix4f driver, float interpolation) {
        if (!initialized) reset(driver);
        Matrix4f inverseDriver = new Matrix4f(driver);
        if (Math.abs(inverseDriver.determinant()) <= 1.0E-8F) return Map.of();
        inverseDriver.invert();
        Vector3f[] local = new Vector3f[positions.length];
        float alpha = Math.max(0.0F, Math.min(1.0F, interpolation));
        for (int i = 0; i < positions.length; i++) {
            Vector3f smooth = new Vector3f(renderPrevious[i]).lerp(positions[i], alpha);
            local[i] = inverseDriver.transformPosition(smooth);
        }
        Map<String, Matrix4f> result = new LinkedHashMap<>();
        for (int i = 1; i < local.length; i++) {
            // A skinned chain bone owns the segment leading to its child. Only the terminal
            // bone has no child and therefore has to use its incoming segment. Driving the first
            // bone from the hidden root-to-joint link rotates all geometry below the mounting
            // ring around the wrong authored axis and makes the chain fold into the weapon.
            boolean incoming = i == local.length - 1;
            Vector3f bindDirection = incoming
                    ? new Vector3f(bindPoints[i]).sub(bindPoints[i - 1])
                    : new Vector3f(bindPoints[i + 1]).sub(bindPoints[i]);
            Vector3f solvedDirection = incoming
                    ? new Vector3f(local[i]).sub(local[i - 1])
                    : new Vector3f(local[i + 1]).sub(local[i]);
            Quaternionf rotation = rotationBetween(bindDirection, solvedDirection);
            Matrix4f global = new Matrix4f()
                    .translate(local[i])
                    .rotate(rotation)
                    .translate(new Vector3f(bindPoints[i]).negate())
                    .mul(bindGlobals[i]);
            result.put(boneNames.get(i - 1), global);
        }
        return Map.copyOf(result);
    }

    Vector3f position(int index) {
        return new Vector3f(positions[index]);
    }

    int pointCount() {
        return positions.length;
    }

    private void transformBindPoints(Matrix4f driver) {
        for (int i = 0; i < bindPoints.length; i++) {
            driver.transformPosition(bindPoints[i], targetBindPoints[i]);
            if (i > 0) lengths[i - 1] = targetBindPoints[i].distance(targetBindPoints[i - 1]);
            if (i > 1) bendLengths[i - 2] = targetBindPoints[i].distance(targetBindPoints[i - 2]);
        }
    }

    private void satisfyDistances(float seconds) {
        for (int segment = 0; segment < lengths.length; segment++) {
            satisfyXpbdDistance(segment, segment + 1, lengths[segment], settings.distanceCompliance(),
                    distanceLambdas, segment, seconds);
        }
    }

    private void satisfyBends(float seconds) {
        for (int bend = 0; bend < bendLengths.length; bend++) {
            satisfyXpbdDistance(bend, bend + 2, bendLengths[bend], settings.bendCompliance(),
                    bendLambdas, bend, seconds);
        }
    }

    private void satisfyXpbdDistance(int first, int second, float restLength, float compliance,
                                     float[] lambdas, int lambdaIndex, float seconds) {
        Vector3f delta = new Vector3f(positions[second]).sub(positions[first]);
        float distance = delta.length();
        if (distance <= EPSILON) return;
        float firstWeight = inverseMasses[first];
        float secondWeight = inverseMasses[second];
        float alpha = compliance / Math.max(EPSILON, seconds * seconds);
        float denominator = firstWeight + secondWeight + alpha;
        if (denominator <= EPSILON) return;
        float constraint = distance - restLength;
        float deltaLambda = (-constraint - alpha * lambdas[lambdaIndex]) / denominator;
        lambdas[lambdaIndex] += deltaLambda;
        delta.mul(1.0F / distance);
        if (firstWeight > 0.0F) positions[first].fma(-firstWeight * deltaLambda, delta);
        if (secondWeight > 0.0F) positions[second].fma(secondWeight * deltaLambda, delta);
    }

    /** The first visible bone rotates around its fixed authored origin at the mounting point. */
    private void limitRootCone() {
        if (positions.length < 3) return;
        float maximum = (float) Math.toRadians(settings.maxAngleDegrees());
        float cosineMaximum = (float) Math.cos(maximum);
        Vector3f reference = new Vector3f(targetBindPoints[2]).sub(targetBindPoints[1]);
        Vector3f current = new Vector3f(positions[2]).sub(positions[1]);
        if (reference.lengthSquared() <= EPSILON || current.lengthSquared() <= EPSILON) return;
        reference.normalize();
        current.normalize();
        float dot = Math.max(-1.0F, Math.min(1.0F, reference.dot(current)));
        if (dot >= cosineMaximum) return;
        Vector3f axis = new Vector3f(reference).cross(current);
        if (axis.lengthSquared() <= EPSILON) axis = orthogonal(reference);
        axis.normalize();
        Vector3f limited = new Quaternionf().fromAxisAngleRad(axis, maximum)
                .transform(reference).mul(lengths[1]);
        positions[2].set(positions[1]).add(limited);
    }

    private void resolveCollisions() {
        if (settings.colliders().isEmpty()) return;
        for (int index = firstMovablePoint(); index < positions.length; index++) {
            Vector3f before = new Vector3f(positions[index]);
            Vector3f local = inverseColliderDriver.transformPosition(new Vector3f(positions[index]));
            Vector3f collisionLocal = inverseColliderMotion.transformPosition(new Vector3f(local));
            float pointRadius = settings.collisionRadius(index - 1);
            for (CharmPhysicsSettings.Collider collider : settings.colliders()) {
                if (collider instanceof CharmPhysicsSettings.Plane plane) {
                    collidePlane(collisionLocal, pointRadius, plane);
                } else if (collider instanceof CharmPhysicsSettings.Sphere sphere) {
                    collideSphere(collisionLocal, pointRadius, sphere.center(), sphere.radius());
                } else if (collider instanceof CharmPhysicsSettings.Capsule capsule) {
                    collideCapsule(collisionLocal, pointRadius, capsule);
                } else if (collider instanceof CharmPhysicsSettings.Box box) {
                    collideBox(collisionLocal, pointRadius, box);
                }
            }
            colliderMotion.transformPosition(collisionLocal, local);
            colliderDriver.transformPosition(local, positions[index]);
            collisionCorrections[index].add(new Vector3f(positions[index]).sub(before));
        }
        resolveRigidBodyProbes();
    }

    private void resolveRigidBodyProbes() {
        for (CharmPhysicsSettings.Probe probe : settings.collisionProbes()) {
            int dynamicIndex = boneNames.indexOf(probe.bone());
            if (dynamicIndex < 0) continue;
            int pointIndex = dynamicIndex + 1;
            Vector3f before = new Vector3f(positions[pointIndex]);
            Vector3f pivot = inverseColliderDriver.transformPosition(new Vector3f(positions[pointIndex]));
            Quaternionf rotation = solvedBoneRotation(pointIndex);
            Vector3f center = rotation.transform(new Vector3f(probe.offset())).add(pivot);
            Vector3f collisionCenter = inverseColliderMotion.transformPosition(new Vector3f(center));
            for (CharmPhysicsSettings.Collider collider : settings.colliders()) {
                if (collider instanceof CharmPhysicsSettings.Plane plane) {
                    collidePlane(collisionCenter, probe.radius(), plane);
                } else if (collider instanceof CharmPhysicsSettings.Sphere sphere) {
                    collideSphere(collisionCenter, probe.radius(), sphere.center(), sphere.radius());
                } else if (collider instanceof CharmPhysicsSettings.Capsule capsule) {
                    collideCapsule(collisionCenter, probe.radius(), capsule);
                } else if (collider instanceof CharmPhysicsSettings.Box box) {
                    collideBox(collisionCenter, probe.radius(), box);
                }
            }
            Vector3f correctedCenter = colliderMotion.transformPosition(collisionCenter, new Vector3f());
            Vector3f correction = correctedCenter.sub(center);
            if (correction.lengthSquared() <= EPSILON) continue;
            pivot.add(correction);
            colliderDriver.transformPosition(pivot, positions[pointIndex]);
            collisionCorrections[pointIndex].add(new Vector3f(positions[pointIndex]).sub(before));
        }
    }

    /** Removes projection energy and applies a small material response instead of letting contacts buzz. */
    private void applyCollisionVelocityResponse() {
        float tangentScale = 1.0F - settings.collisionFriction();
        for (int index = firstMovablePoint(); index < positions.length; index++) {
            Vector3f correction = collisionCorrections[index];
            if (correction.lengthSquared() <= EPSILON) continue;
            Vector3f normal = new Vector3f(correction).normalize();
            Vector3f velocity = new Vector3f(positions[index]).sub(previous[index]).sub(correction);
            float normalSpeed = velocity.dot(normal);
            Vector3f tangent = new Vector3f(velocity).fma(-normalSpeed, normal).mul(tangentScale);
            float resolvedNormalSpeed = normalSpeed < 0.0F
                    ? -normalSpeed * settings.collisionRestitution() : normalSpeed;
            Vector3f resolvedVelocity = tangent.fma(resolvedNormalSpeed, normal);
            previous[index].set(positions[index]).sub(resolvedVelocity);
        }
    }

    private Quaternionf solvedBoneRotation(int pointIndex) {
        Vector3f[] local = new Vector3f[positions.length];
        for (int index = 0; index < positions.length; index++) {
            local[index] = inverseColliderDriver.transformPosition(new Vector3f(positions[index]));
        }
        boolean incoming = pointIndex == local.length - 1;
        Vector3f bindDirection = incoming
                ? new Vector3f(bindPoints[pointIndex]).sub(bindPoints[pointIndex - 1])
                : new Vector3f(bindPoints[pointIndex + 1]).sub(bindPoints[pointIndex]);
        Vector3f solvedDirection = incoming
                ? new Vector3f(local[pointIndex]).sub(local[pointIndex - 1])
                : new Vector3f(local[pointIndex + 1]).sub(local[pointIndex]);
        return rotationBetween(bindDirection, solvedDirection);
    }

    private void updateColliderDriver(Matrix4f driver) {
        colliderDriver.set(driver);
        inverseColliderDriver.set(driver);
        if (Math.abs(inverseColliderDriver.determinant()) > 1.0E-8F) inverseColliderDriver.invert();
    }

    private void updateColliderMotion(Matrix4f motion) {
        colliderMotion.set(motion == null ? new Matrix4f() : motion);
        inverseColliderMotion.set(colliderMotion);
        if (Math.abs(inverseColliderMotion.determinant()) > 1.0E-8F) inverseColliderMotion.invert();
        else {
            colliderMotion.identity();
            inverseColliderMotion.identity();
        }
    }

    private int firstMovablePoint() {
        return positions.length > 2 ? 2 : 1;
    }

    private void pinAnchors() {
        positions[0].set(targetBindPoints[0]);
        if (positions.length > 2) positions[1].set(targetBindPoints[1]);
    }

    private void pinFirstBoneOrigin() {
        if (positions.length <= 2) return;
        positions[1].set(targetBindPoints[1]);
        previous[1].set(targetBindPoints[1]);
        renderPrevious[1].set(targetBindPoints[1]);
    }

    private static void collidePlane(Vector3f point, float radius, CharmPhysicsSettings.Plane plane) {
        float distance = new Vector3f(point).sub(plane.point()).dot(plane.normal());
        if (distance < radius) point.fma(radius - distance, plane.normal());
    }

    private static void collideSphere(Vector3f point, float pointRadius, Vector3f center, float radius) {
        Vector3f delta = new Vector3f(point).sub(center);
        float minimum = radius + pointRadius;
        float distanceSquared = delta.lengthSquared();
        if (distanceSquared >= minimum * minimum) return;
        if (distanceSquared <= EPSILON) delta.set(1.0F, 0.0F, 0.0F);
        else delta.mul(1.0F / (float) Math.sqrt(distanceSquared));
        point.set(center).fma(minimum, delta);
    }

    private static void collideCapsule(Vector3f point, float pointRadius,
                                       CharmPhysicsSettings.Capsule capsule) {
        Vector3f axis = new Vector3f(capsule.to()).sub(capsule.from());
        float lengthSquared = axis.lengthSquared();
        float projection = lengthSquared <= EPSILON ? 0.0F
                : Math.max(0.0F, Math.min(1.0F,
                new Vector3f(point).sub(capsule.from()).dot(axis) / lengthSquared));
        Vector3f closest = new Vector3f(capsule.from()).fma(projection, axis);
        collideSphere(point, pointRadius, closest, capsule.radius());
    }

    private static void collideBox(Vector3f point, float radius, CharmPhysicsSettings.Box box) {
        Vector3f closest = new Vector3f(
                Math.max(box.min().x, Math.min(box.max().x, point.x)),
                Math.max(box.min().y, Math.min(box.max().y, point.y)),
                Math.max(box.min().z, Math.min(box.max().z, point.z)));
        Vector3f delta = new Vector3f(point).sub(closest);
        float distanceSquared = delta.lengthSquared();
        if (distanceSquared > EPSILON) {
            if (distanceSquared >= radius * radius) return;
            point.set(closest).fma(radius / (float) Math.sqrt(distanceSquared), delta);
            return;
        }

        float minX = point.x - box.min().x;
        float maxX = box.max().x - point.x;
        float minY = point.y - box.min().y;
        float maxY = box.max().y - point.y;
        float minZ = point.z - box.min().z;
        float maxZ = box.max().z - point.z;
        float nearest = minX;
        int face = 0;
        if (maxX < nearest) { nearest = maxX; face = 1; }
        if (minY < nearest) { nearest = minY; face = 2; }
        if (maxY < nearest) { nearest = maxY; face = 3; }
        if (minZ < nearest) { nearest = minZ; face = 4; }
        if (maxZ < nearest) { face = 5; }
        switch (face) {
            case 0 -> point.x = box.min().x - radius;
            case 1 -> point.x = box.max().x + radius;
            case 2 -> point.y = box.min().y - radius;
            case 3 -> point.y = box.max().y + radius;
            case 4 -> point.z = box.min().z - radius;
            default -> point.z = box.max().z + radius;
        }
    }

    private static void followRotation(Vector3f point, Vector3f oldRoot, Vector3f newRoot,
                                       Quaternionf delta, float weight) {
        Vector3f rotated = new Vector3f(point).sub(oldRoot);
        delta.transform(rotated).add(newRoot);
        point.lerp(rotated, weight);
    }

    private static Quaternionf rotationBetween(Vector3f from, Vector3f to) {
        if (from.lengthSquared() <= EPSILON || to.lengthSquared() <= EPSILON) return new Quaternionf();
        return new Quaternionf().rotationTo(from.normalize(), to.normalize());
    }

    private static Vector3f orthogonal(Vector3f vector) {
        Vector3f basis = Math.abs(vector.y) < 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        return vector.cross(basis, new Vector3f());
    }

    private static boolean finite(Vector3f vector) {
        return Float.isFinite(vector.x) && Float.isFinite(vector.y) && Float.isFinite(vector.z);
    }
}
