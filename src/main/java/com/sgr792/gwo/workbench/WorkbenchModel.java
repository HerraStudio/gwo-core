package com.sgr792.gwo.workbench;

import com.google.gson.*;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class WorkbenchModel {
    public record Face(String side, float u, float v, float width, float height) {}

    public record Cube(String bone, AABB box, List<Face> faces) {}

    public static final List<Cube> CUBES = load();
    // Vanilla-style single boxes, shared across every facing and instance.
    private static final VoxelShape LOWER = Shapes.block();
    private static final VoxelShape UPPER = Shapes.empty();

    static JsonObject read(String file) {
        String path = "/assets/gwo/models/block/gunsmith_workbench/" + file;
        try (var in = Objects.requireNonNull(WorkbenchModel.class.getResourceAsStream(path), path);
                var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static double n(JsonArray a, int i) {
        return a.get(i).getAsDouble();
    }

    private static List<Cube> load() {
        List<Cube> out = new ArrayList<>();
        var geo =
                read("gwo_gunsmith_workbench.geo.json")
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject();
        var d = geo.getAsJsonObject("description");
        float tw = d.get("texture_width").getAsFloat(), th = d.get("texture_height").getAsFloat();
        for (var b : geo.getAsJsonArray("bones")) {
            var bone = b.getAsJsonObject();
            for (var c : bone.getAsJsonArray("cubes")) {
                var cube = c.getAsJsonObject();
                var o = cube.getAsJsonArray("origin");
                var s = cube.getAsJsonArray("size");
                double x = -(n(o, 0) + n(s, 0)) / 16, y = n(o, 1) / 16, z = n(o, 2) / 16;
                List<Face> faces = new ArrayList<>();
                for (var f : cube.getAsJsonObject("uv").entrySet()) {
                    var u = f.getValue().getAsJsonObject().getAsJsonArray("uv");
                    var v = f.getValue().getAsJsonObject().getAsJsonArray("uv_size");
                    float U = (float) n(u, 0),
                            V = (float) n(u, 1),
                            w = (float) n(v, 0),
                            h = (float) n(v, 1);
                    if (f.getKey().equals("up") || f.getKey().equals("down")) {
                        U += w;
                        V += h;
                        w = -w;
                        h = -h;
                    }
                    faces.add(new Face(f.getKey(), U / tw, V / th, w / tw, h / th));
                }
                out.add(
                        new Cube(
                                bone.get("name").getAsString(),
                                new AABB(
                                        x,
                                        y,
                                        z,
                                        x + n(s, 0) / 16,
                                        y + n(s, 1) / 16,
                                        z + n(s, 2) / 16),
                                List.copyOf(faces)));
            }
        }
        return List.copyOf(out);
    }

    public static float angle(Direction f) {
        return 180 - f.toYRot();
    }

    public static VoxelShape shape(Direction f, int part) {
        return part < 2 ? LOWER : UPPER;
    }
}
