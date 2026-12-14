package com.sgr792.gwo.entity.target;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Small immutable reader for the bundled Bedrock target, used for the animated model. */
public final class TrainingTargetModel {
    public static final TrainingTargetModel INSTANCE = new TrainingTargetModel();
    public static final double FALL_SECONDS = 0.25;
    public static final double RESET_START = 1.25;
    public static final double CYCLE_SECONDS = 1.7;
    public record Face(String side, float u, float v, float width, float height) {}
    /** Authored box plus its fixed Z rotation; moving-board rotation is applied afterwards. */
    public record Cube(String bone, AABB box, List<Face> faces, Vec3 rotationPivot, double rotation) {
        public Vec3 toModel(Vec3 point) {
            return rotation==0?point:rotateZ(point.subtract(rotationPivot),rotation).add(rotationPivot);
        }
        public Vec3 normalToModel(Vec3 normal) { return rotation==0?normal:rotateZ(normal,rotation); }
    }
    private record Key(double time, double angle) {}
    public final List<Cube> cubes;
    public final Vec3 pivot;
    private final List<Key> fall;
    private final List<Key> reset;

    private TrainingTargetModel() {
        Geometry geometry = loadGeometry("gwo_training_target.geo.json");
        cubes = geometry.cubes();
        pivot = geometry.pivot();
        JsonObject animations=read("gwo_training_target.animation.json").getAsJsonObject("animations");
        fall=keys(animations,"hit_fall"); reset=keys(animations,"reset");
    }

    public record Geometry(List<Cube> cubes, Vec3 pivot) {}

    public static Geometry loadGeometry(String resource) {
        JsonObject geo = read(resource).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var description = geo.getAsJsonObject("description");
        float tw = description.get("texture_width").getAsFloat(), th = description.get("texture_height").getAsFloat();
        List<Cube> parsed = new ArrayList<>();
        Vec3 targetPivot = null;
        for (JsonElement element : geo.getAsJsonArray("bones")) {
            JsonObject bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            if (name.equals("target_board")) {
                JsonArray p = bone.getAsJsonArray("pivot");
                targetPivot = new Vec3(-num(p,0)/16, num(p,1)/16, num(p,2)/16);
            }
            for (JsonElement value : bone.getAsJsonArray("cubes")) {
                JsonObject cube = value.getAsJsonObject();
                JsonArray o = cube.getAsJsonArray("origin"), s = cube.getAsJsonArray("size");
                double x = -(num(o,0)+num(s,0))/16, y = num(o,1)/16, z = num(o,2)/16;
                AABB box = new AABB(x,y,z,x+num(s,0)/16,y+num(s,1)/16,z+num(s,2)/16);
                List<Face> faces = new ArrayList<>();
                for (var entry : cube.getAsJsonObject("uv").entrySet()) {
                    var f = entry.getValue().getAsJsonObject();
                    var uv = f.getAsJsonArray("uv"); var size = f.getAsJsonArray("uv_size");
                    float u=(float)num(uv,0), v=(float)num(uv,1), w=(float)num(size,0), h=(float)num(size,1);
                    if (entry.getKey().equals("up") || entry.getKey().equals("down")) { u+=w; v+=h; w=-w; h=-h; }
                    faces.add(new Face(entry.getKey(),u/tw,v/th,w/tw,h/th));
                }
                Vec3 cubePivot=Vec3.ZERO;double cubeRotation=0;
                if(cube.has("rotation")) {
                    JsonArray r=cube.getAsJsonArray("rotation"),p=cube.getAsJsonArray("pivot");
                    if(Math.abs(num(r,0))>1e-9 || Math.abs(num(r,1))>1e-9)
                        throw new IllegalArgumentException("Target cubes support Z rotation only");
                    cubePivot=new Vec3(-num(p,0)/16,num(p,1)/16,num(p,2)/16);
                    // Bedrock stores the Blockbench Z angle alongside its mirrored X pivot.
                    cubeRotation=Math.toRadians(num(r,2));
                }
                Cube part = new Cube(name,box,List.copyOf(faces),cubePivot,cubeRotation);
                parsed.add(part);
            }
        }
        return new Geometry(List.copyOf(parsed), Objects.requireNonNull(targetPivot));
    }

    private static JsonObject read(String name) {
        String path="/assets/gwo/models/entity/training_target/"+name;
        try (var stream=Objects.requireNonNull(TrainingTargetModel.class.getResourceAsStream(path),path);
             var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
    private static double num(JsonArray a,int i) { return a.get(i).getAsDouble(); }
    private static List<Key> keys(JsonObject all,String name) {
        var rotation=all.getAsJsonObject("animation.gwo_training_target."+name)
                .getAsJsonObject("bones").getAsJsonObject("target_board").getAsJsonObject("rotation");
        return rotation.entrySet().stream().map(e->new Key(Double.parseDouble(e.getKey()),-num(e.getValue().getAsJsonArray(),0)))
                .sorted(Comparator.comparingDouble(Key::time)).toList();
    }
    private static double sample(List<Key> keys,double t) {
        if(t<=keys.getFirst().time) return keys.getFirst().angle;
        for(int i=1;i<keys.size();i++) {
            Key a=keys.get(i-1),b=keys.get(i);
            if(t<=b.time) return a.angle+(b.angle-a.angle)*(t-a.time)/(b.time-a.time);
        }
        return keys.getLast().angle;
    }
    public double angle(double elapsed) {
        if(elapsed<0 || elapsed>=CYCLE_SECONDS) return 0;
        return elapsed<RESET_START ? sample(fall,elapsed) : sample(reset,elapsed-RESET_START);
    }
    public static Vec3 rotateX(Vec3 v,double radians) {
        double c=Math.cos(radians),s=Math.sin(radians);
        return new Vec3(v.x,v.y*c-v.z*s,v.y*s+v.z*c);
    }
    public static Vec3 rotateY(Vec3 v,double radians) {
        double c=Math.cos(radians),s=Math.sin(radians);
        return new Vec3(v.x*c+v.z*s,v.y,-v.x*s+v.z*c);
    }
    public static Vec3 rotateZ(Vec3 v,double radians) {
        double c=Math.cos(radians),s=Math.sin(radians);
        return new Vec3(v.x*c-v.y*s,v.x*s+v.y*c,v.z);
    }
    /** Render bounds include the moving plate throughout its fall. */
    public static AABB renderBounds(Vec3 position,float yaw) {
        double minX=Double.POSITIVE_INFINITY,minZ=Double.POSITIVE_INFINITY;
        double maxX=Double.NEGATIVE_INFINITY,maxZ=Double.NEGATIVE_INFINITY;
        for(double x:new double[]{-.55,.55})for(double z:new double[]{-.5,1.85}) {
            Vec3 p=rotateY(new Vec3(x,0,z),-Math.toRadians(yaw)).add(position);
            minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);minZ=Math.min(minZ,p.z);maxZ=Math.max(maxZ,p.z);
        }
        return new AABB(minX,position.y,minZ,maxX,position.y+2.05,maxZ);
    }
}
