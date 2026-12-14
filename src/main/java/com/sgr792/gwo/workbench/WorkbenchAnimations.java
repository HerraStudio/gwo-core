package com.sgr792.gwo.workbench;

import com.google.gson.*;

import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Immutable authored tracks, shared by all visible workbenches. */
public final class WorkbenchAnimations {
    public record Pose(Vec3 position, Vec3 rotation) {
        public static final Pose IDLE = new Pose(Vec3.ZERO, Vec3.ZERO);
    }

    private record Track(
            NavigableMap<Double, Vec3> positions, NavigableMap<Double, Vec3> rotations) {}

    private record Clip(double length, Map<String, Track> bones) {}

    private static final Map<String, Clip> CLIPS = load();
    private static final Map<String, Vec3> PIVOTS = pivots();

    private static Vec3 vector(JsonArray a, boolean rotation) {
        return new Vec3(
                        -a.get(0).getAsDouble(),
                        (rotation ? -1 : 1) * a.get(1).getAsDouble(),
                        a.get(2).getAsDouble())
                .scale(rotation ? 1 : 1.0 / 16);
    }

    private static NavigableMap<Double, Vec3> keys(JsonObject bone, String channel) {
        TreeMap<Double, Vec3> out = new TreeMap<>();
        if (bone.has(channel))
            for (var e : bone.getAsJsonObject(channel).entrySet())
                out.put(
                        Double.parseDouble(e.getKey()),
                        vector(e.getValue().getAsJsonArray(), channel.equals("rotation")));
        return Collections.unmodifiableNavigableMap(out);
    }

    private static Map<String, Clip> load() {
        Map<String, Clip> out = new HashMap<>();
        var animations =
                WorkbenchModel.read("gwo_gunsmith_workbench.animation.json")
                        .getAsJsonObject("animations");
        for (String type : List.of("ammo", "firearm", "attachment")) {
            var a = animations.getAsJsonObject("animation.gwo_gunsmith_workbench.craft_" + type);
            Map<String, Track> bones = new HashMap<>();
            for (var e : a.getAsJsonObject("bones").entrySet()) {
                var b = e.getValue().getAsJsonObject();
                bones.put(e.getKey(), new Track(keys(b, "position"), keys(b, "rotation")));
            }
            out.put(type, new Clip(a.get("animation_length").getAsDouble(), Map.copyOf(bones)));
        }
        return Map.copyOf(out);
    }

    private static Map<String, Vec3> pivots() {
        Map<String, Vec3> out = new HashMap<>();
        for (var e :
                WorkbenchModel.read("gwo_gunsmith_workbench.geo.json")
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")) {
            var b = e.getAsJsonObject();
            out.put(b.get("name").getAsString(), vector(b.getAsJsonArray("pivot"), false));
        }
        return Map.copyOf(out);
    }

    public static String type(String type) {
        return "firearm".equals(type)
                ? "firearm"
                : "attachment".equals(type) ? "attachment" : "ammo";
    }

    public static double length(String type) {
        return CLIPS.get(type(type)).length();
    }

    public static Vec3 pivot(String bone) {
        return PIVOTS.getOrDefault(bone, Vec3.ZERO);
    }

    private static Vec3 sample(NavigableMap<Double, Vec3> keys, double time) {
        if (keys.isEmpty()) return Vec3.ZERO;
        var a = keys.floorEntry(time);
        var b = keys.ceilingEntry(time);
        if (a == null) return keys.firstEntry().getValue();
        if (b == null || a.getKey().equals(b.getKey())) return a.getValue();
        return a.getValue().lerp(b.getValue(), (time - a.getKey()) / (b.getKey() - a.getKey()));
    }

    private static final Map<String, Map<String, Pose>> IDLE_POSES = idlePoses();

    private static Map<String, Map<String, Pose>> idlePoses() {
        Map<String, Map<String, Pose>> result = new HashMap<>();
        CLIPS.forEach(
                (name, clip) -> {
                    Map<String, Pose> poses = new HashMap<>();
                    clip.bones()
                            .forEach(
                                    (bone, track) ->
                                            poses.put(
                                                    bone,
                                                    new Pose(
                                                            sample(track.positions(), 0),
                                                            sample(track.rotations(), 0))));
                    result.put(name, Map.copyOf(poses));
                });
        return Map.copyOf(result);
    }

    public static Pose pose(String type, String bone, double seconds) {
        if (seconds == 0) return IDLE_POSES.get(type(type)).getOrDefault(bone, Pose.IDLE);
        var c = CLIPS.get(type(type));
        var t = c.bones().get(bone);
        if (t == null) return Pose.IDLE;
        double time = Math.max(0, seconds) % c.length();
        return new Pose(sample(t.positions(), time), sample(t.rotations(), time));
    }

    /** Fit whole cycles to the recipe duration, so completion never snaps from mid-stroke. */
    public static double time(String type, double elapsed, int ticks) {
        double duration = Math.max(1, ticks) / 20.0, length = length(type);
        return Math.clamp(elapsed / duration, 0, 1)
                * Math.max(1, Math.round(duration / length))
                * length;
    }
}
