package com.sgr792.gwo.client;

import com.google.gson.*;
import com.sgr792.gwo.client.jme.GwoJmeModelLoader;
import com.sgr792.gwo.client.jme.JmeRuntimeModel;
import com.sgr792.gwo.client.model.bone.*;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Transitional rigid routing data. Contains no vertex arrays; animation/skeleton migration is separate. */
final class NativeRigidModelDescription {
    private NativeRigidModelDescription() {}
    private static Matrix4f matrix(JsonElement value) {
        var array=value.getAsJsonArray();
        if(array.size()!=16)throw new IllegalArgumentException("Invalid native matrix");
        float[] values=new float[16];
        for(int i=0;i<16;i++) {
            values[i]=array.get(i).getAsFloat();
            if(!Float.isFinite(values[i]))throw new IllegalArgumentException("Non-finite native matrix");
        }
        return new Matrix4f().set(values);
    }
    static GltfModelCache.BakedGltfModel decode(JsonObject data, GwoJmeModelLoader.LoadedModel loaded) {
        boolean privateBind=data.has("privateBind")&&data.get("privateBind").getAsBoolean();
        List<BoneModelData> bones=new ArrayList<>();
        Map<String,BoneModelData> byName=new LinkedHashMap<>();
        for(var entry:data.getAsJsonArray("bones")) {
            var item=entry.getAsJsonObject();
            String name=item.get("name").getAsString(), parent=item.has("parent")?item.get("parent").getAsString():null;
            var bone=privateBind?BoneModelData.nativeRouting(item.get("id").getAsInt(),name,parent)
                    :new BoneModelData(item.get("id").getAsInt(),name,parent,matrix(item.get("local")),matrix(item.get("global")));
            if(byName.put(name,bone)!=null||bones.size()>=10000)throw new IllegalArgumentException("Invalid native bones");
            bones.add(bone);
        }
        for(var bone:bones)if(bone.parentName()!=null) {
            var parent=byName.get(bone.parentName());
            if(parent==null)throw new IllegalArgumentException("Missing native parent");
            var cursor=parent;
            for(int steps=0;cursor!=null;steps++) {
                if(cursor==bone||steps>=bones.size())throw new IllegalArgumentException("Cyclic native bones");
                cursor=byName.get(cursor.parentName());
            }
            parent.addChild(bone);
        }
        List<BoneMeshModel.Segment> segments=new ArrayList<>();int first=0;
        for(var entry:data.getAsJsonArray("segments")) {
            var item=entry.getAsJsonObject();int count=item.get("count").getAsInt();
            if(count<=0||count>2_000_000-first)throw new IllegalArgumentException("Invalid native vertex count");
            var extent=item.getAsJsonArray("bounds");
            if(extent==null||extent.size()!=6)throw new IllegalArgumentException("Missing native segment bounds");
            var bounds=new ModelBounds(extent.get(0).getAsFloat(),extent.get(1).getAsFloat(),extent.get(2).getAsFloat(),
                    extent.get(3).getAsFloat(),extent.get(4).getAsFloat(),extent.get(5).getAsFloat());
            segments.add(new BoneMeshModel.Segment(item.get("bone").getAsInt(),item.get("name").getAsString(),
                    item.get("mesh").getAsString(),first,first+count,List.of(),bounds));first+=count;
        }
        Map<String,GltfModelCache.NodeInfo> nodes=new LinkedHashMap<>();
        Map<String,Vector3f> anchors=new LinkedHashMap<>();
        for(var entry:data.getAsJsonArray("nodes")) {
            var item=entry.getAsJsonObject();String name=item.get("name").getAsString();
            if(privateBind){nodes.put(name,new GltfModelCache.NodeInfo(item.has("parent")?item.get("parent").getAsString():null,null,null,true));continue;}
            Matrix4f global=matrix(item.get("global"));
            nodes.put(name,new GltfModelCache.NodeInfo(item.has("parent")?item.get("parent").getAsString():null,matrix(item.get("local")),global));
            anchors.put(name,global.getTranslation(new Vector3f()));
        }
        List<GltfModelCache.NodeMesh> meshes=new ArrayList<>();
        Set<String> weighted=new HashSet<>();
        for(var entry:data.getAsJsonArray("meshes")) {
            var item=entry.getAsJsonObject();List<String> path=new ArrayList<>();
            if(item.has("weighted")&&item.get("weighted").getAsBoolean())weighted.add(item.get("name").getAsString());
            for(var part:item.getAsJsonArray("path"))path.add(part.getAsString());
            Matrix4f global=privateBind?null:matrix(item.get("global"));
            meshes.add(new GltfModelCache.NodeMesh(item.get("name").getAsString(),privateBind?null:global.getTranslation(new Vector3f()),
                    List.copyOf(path),global,item.get("skin").getAsInt(),List.of(),List.of()));
        }
        BoneModelData root=bones.isEmpty()?null:bones.getFirst();
        if(loaded.control()!=null) {
            root=bones.stream().filter(b->"root".equals(b.name())||"root_bone".equals(b.name()))
                    .min(Comparator.comparingInt(BoneModelData::id)).orElseGet(()->bones.stream()
                            .filter(b->b.parent()==null).min(Comparator.comparingInt(BoneModelData::id)).orElse(null));
        }
        var mesh=BoneMeshModel.nativeDescription(root,bones,segments);
        Map<Integer,GltfModelCache.Skin> skins=new LinkedHashMap<>();
        for(var entry:data.getAsJsonArray("skins")) {
            var item=entry.getAsJsonObject();List<String> names=new ArrayList<>();List<Matrix4f> inverse=new ArrayList<>();
            for(var name:item.getAsJsonArray("names"))names.add(name.getAsString());
            if(privateBind){skins.put(item.get("index").getAsInt(),new GltfModelCache.Skin(List.copyOf(names),List.of(),true));continue;}
            for(var value:item.getAsJsonArray("inverse"))inverse.add(matrix(value));
            if(names.size()!=inverse.size())throw new IllegalArgumentException("Invalid native skin description");
            skins.put(item.get("index").getAsInt(),new GltfModelCache.Skin(List.copyOf(names),List.copyOf(inverse)));
        }
        var runtime=privateBind||loaded.control()==null?null:new JmeRuntimeModel(loaded.spatial(),loaded.control(),bones.stream()
                .map(b->new JmeRuntimeModel.Bone(b.id(),b.name(),b.parentName(),b.bindLocal(),b.bindGlobal())).toList());
        var result=new GltfModelCache.BakedGltfModel(List.of(),List.copyOf(meshes),Map.copyOf(anchors),nodes,
                Map.copyOf(skins),loaded.runtimeAnimations(),runtime,mesh);
        result.nativeDeformingMeshes=Set.copyOf(weighted);
        if(data.has("previewBounds")) {
            var value=data.getAsJsonArray("previewBounds");
            if(value.size()!=6)throw new IllegalArgumentException("Invalid native preview envelope");
            result.nativePreviewBounds=new ModelBounds(value.get(0).getAsFloat(),value.get(1).getAsFloat(),value.get(2).getAsFloat(),
                    value.get(3).getAsFloat(),value.get(4).getAsFloat(),value.get(5).getAsFloat());
        }
        return result;
    }
}
