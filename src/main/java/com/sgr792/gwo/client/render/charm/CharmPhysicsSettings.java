package com.sgr792.gwo.client.render.charm;
import static com.sgr792.gwo.content.ModuleStateValues.bool;
import static com.sgr792.gwo.content.ModuleStateValues.decimal;
import static com.sgr792.gwo.content.ModuleStateValues.integer;

import com.sgr792.gwo.client.GltfModelCache;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.joml.Vector3f;

/** Immutable, content-defined settings for one rigid weapon-charm bone chain. */
public record CharmPhysicsSettings(boolean enabled,
                                   String rootBone,
                                   List<String> bones,
                                   float gravity,
                                   float velocityDamping,
                                   float linearInertia,
                                   float angularInertia,
                                   int constraintIterations,
                                   float maxAngleDegrees,
                                   float distanceCompliance,
                                   float bendCompliance,
                                   float terminalMass,
                                   float collisionFriction,
                                   float collisionRestitution,
                                   boolean firstPerson,
                                   boolean thirdPerson,
                                   boolean stowed,
                                   float maxRenderDistance,
                                   float resetDistance,
                                   String collisionAnchorBone,
                                   List<Float> collisionRadii,
                                   List<Collider> colliders,
                                   List<Probe> collisionProbes) {
    public static CharmPhysicsSettings fromStates(Map<String, String> states) {
        Map<String, String> safe = states == null ? Map.of() : states;
        String rawBones = safe.getOrDefault("charm_physics_bones", "");
        List<String> bones = Arrays.stream(rawBones.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
        return new CharmPhysicsSettings(
                bool(safe, "charm_physics_enabled", false),
                safe.getOrDefault("charm_physics_root_bone", "tag_cosmetic").trim(),
                bones,
                decimal(safe, "charm_physics_gravity", 1.0F),
                clamp(decimal(safe, "charm_physics_velocity_damping", 0.10F), 0.0F, 0.99F),
                clamp(decimal(safe, "charm_physics_linear_inertia", 0.75F), 0.0F, 1.0F),
                clamp(decimal(safe, "charm_physics_angular_inertia", 0.85F), 0.0F, 1.0F),
                Math.max(1, Math.min(8, integer(safe, "charm_physics_constraint_iterations", 3))),
                clamp(decimal(safe, "charm_physics_max_angle", 58.0F), 1.0F, 179.0F),
                clamp(decimal(safe, "charm_physics_distance_compliance", 0.000002F), 0.0F, 1.0F),
                clamp(decimal(safe, "charm_physics_bend_compliance", 0.0005F), 0.0F, 1.0F),
                clamp(decimal(safe, "charm_physics_terminal_mass", 2.5F), 0.1F, 100.0F),
                clamp(decimal(safe, "charm_physics_collision_friction", 0.45F), 0.0F, 1.0F),
                clamp(decimal(safe, "charm_physics_collision_restitution", 0.05F), 0.0F, 1.0F),
                bool(safe, "charm_physics_first_person", true),
                bool(safe, "charm_physics_third_person", true),
                bool(safe, "charm_physics_stowed", true),
                Math.max(1.0F, decimal(safe, "charm_physics_max_render_distance", 32.0F)),
                Math.max(0.1F, decimal(safe, "charm_physics_reset_distance", 1.5F)),
                safe.getOrDefault("charm_physics_collision_anchor_bone", "").trim(),
                decimals(safe.getOrDefault("charm_physics_collision_radii", "")),
                colliders(safe),
                probes(safe, bones));
    }

    /** Keeps source compatibility for tests and integrations written before the XPBD tuning fields existed. */
    public CharmPhysicsSettings(boolean enabled,
                                String rootBone,
                                List<String> bones,
                                float gravity,
                                float velocityDamping,
                                float linearInertia,
                                float angularInertia,
                                int constraintIterations,
                                float maxAngleDegrees,
                                boolean firstPerson,
                                boolean thirdPerson,
                                boolean stowed,
                                float maxRenderDistance,
                                float resetDistance,
                                String collisionAnchorBone,
                                List<Float> collisionRadii,
                                List<Collider> colliders,
                                List<Probe> collisionProbes) {
        this(enabled, rootBone, bones, gravity, velocityDamping, linearInertia, angularInertia,
                constraintIterations, maxAngleDegrees, 0.000002F, 0.0005F, 2.5F, 0.45F, 0.05F,
                firstPerson, thirdPerson, stowed, maxRenderDistance, resetDistance,
                collisionAnchorBone, collisionRadii, colliders, collisionProbes);
    }

    public boolean validFor(GltfModelCache.BakedGltfModel model) {
        if (!enabled || model == null || rootBone == null || rootBone.isBlank() || bones.isEmpty()) return false;
        String parent = rootBone;
        if (model.nodeInfo(parent) == null) return false;
        for (String bone : bones) {
            GltfModelCache.NodeInfo info = model.nodeInfo(bone);
            if (info == null || !parent.equals(info.parent())) return false;
            parent = bone;
        }
        return true;
    }




    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public float collisionRadius(int dynamicBoneIndex) {
        if (dynamicBoneIndex < 0 || dynamicBoneIndex >= collisionRadii.size()) return 0.0F;
        return Math.max(0.0F, collisionRadii.get(dynamicBoneIndex));
    }

    private static List<Collider> colliders(Map<String, String> states) {
        int count = Math.max(0, integer(states, "charm_physics_collider_count", 0));
        java.util.ArrayList<Collider> result = new java.util.ArrayList<>();
        for (int index = 0; index < count; index++) {
            String prefix = "charm_physics_collider_" + index + "_";
            String type = states.getOrDefault(prefix + "type", "").trim().toLowerCase(java.util.Locale.ROOT);
            Collider collider = switch (type) {
                case "plane" -> {
                    Vector3f normal = vector(states.get(prefix + "normal"));
                    if (normal != null && normal.lengthSquared() > 1.0E-8F) normal.normalize();
                    Vector3f point = vector(states.get(prefix + "point"));
                    yield normal == null || point == null ? null : new Plane(point, normal);
                }
                case "sphere" -> {
                    Vector3f center = vector(states.get(prefix + "center"));
                    float radius = Math.max(0.001F, decimal(states, prefix + "radius", 0.1F));
                    yield center == null ? null : new Sphere(center, radius);
                }
                case "capsule" -> {
                    Vector3f from = vector(states.get(prefix + "from"));
                    Vector3f to = vector(states.get(prefix + "to"));
                    float radius = Math.max(0.001F, decimal(states, prefix + "radius", 0.1F));
                    yield from == null || to == null || from.distanceSquared(to) <= 1.0E-8F
                            ? null : new Capsule(from, to, radius);
                }
                case "box" -> {
                    Vector3f min = vector(states.get(prefix + "min"));
                    Vector3f max = vector(states.get(prefix + "max"));
                    yield min == null || max == null || min.x >= max.x || min.y >= max.y || min.z >= max.z
                            ? null : new Box(min, max);
                }
                default -> null;
            };
            if (collider != null) result.add(collider);
        }
        return List.copyOf(result);
    }

    private static List<Probe> probes(Map<String, String> states, List<String> bones) {
        int count = Math.max(0, integer(states, "charm_physics_probe_count", 0));
        java.util.ArrayList<Probe> result = new java.util.ArrayList<>();
        for (int index = 0; index < count; index++) {
            String prefix = "charm_physics_probe_" + index + "_";
            String bone = states.getOrDefault(prefix + "bone", "").trim();
            Vector3f offset = vector(states.get(prefix + "offset"));
            float radius = Math.max(0.001F, decimal(states, prefix + "radius", 0.1F));
            if (bones.contains(bone) && offset != null) result.add(new Probe(bone, offset, radius));
        }
        return List.copyOf(result);
    }

    private static List<Float> decimals(String value) {
        if (value == null || value.isBlank()) return List.of();
        java.util.ArrayList<Float> result = new java.util.ArrayList<>();
        for (String part : value.split(",")) {
            try {
                float parsed = Float.parseFloat(part.trim());
                if (Float.isFinite(parsed)) result.add(Math.max(0.0F, parsed));
            } catch (NumberFormatException ignored) {
            }
        }
        return List.copyOf(result);
    }

    private static Vector3f vector(String value) {
        if (value == null || value.isBlank()) return null;
        String[] parts = value.split(",");
        if (parts.length != 3) return null;
        try {
            float x = Float.parseFloat(parts[0].trim());
            float y = Float.parseFloat(parts[1].trim());
            float z = Float.parseFloat(parts[2].trim());
            return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
                    ? new Vector3f(x, y, z) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public sealed interface Collider permits Plane, Sphere, Capsule, Box {
    }

    public record Plane(Vector3f point, Vector3f normal) implements Collider {
        public Plane {
            point = new Vector3f(point);
            normal = new Vector3f(normal);
        }
    }

    public record Sphere(Vector3f center, float radius) implements Collider {
        public Sphere {
            center = new Vector3f(center);
        }
    }

    public record Capsule(Vector3f from, Vector3f to, float radius) implements Collider {
        public Capsule {
            from = new Vector3f(from);
            to = new Vector3f(to);
        }
    }

    public record Box(Vector3f min, Vector3f max) implements Collider {
        public Box {
            min = new Vector3f(min);
            max = new Vector3f(max);
        }
    }

    public record Probe(String bone, Vector3f offset, float radius) {
        public Probe {
            offset = new Vector3f(offset);
        }
    }
}
