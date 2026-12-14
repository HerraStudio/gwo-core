package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.render.context.PoseUpdate;
import com.sgr792.gwo.media.RuntimePose;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** Translates script-selected layers without inspecting protected bones or tracks. */
public final class NativeRuntimePoseGraph {
    private NativeRuntimePoseGraph() {}

    public static RuntimePose.Graph compile(RuntimePoseGraph.Graph graph, PoseUpdate update,
                                             UnaryOperator<String> clipResolver) {
        if(graph==null||clipResolver==null)throw new IllegalArgumentException("Native graph and clip resolver required");
        if(update!=null&&update.layerCount()!=graph.layers().size())
            throw new IllegalArgumentException("Native pose update belongs to a different graph");
        List<RuntimePose.Layer> layers=new ArrayList<>();
        for(int i=0;i<graph.layers().size();i++) {
            var node=graph.layers().get(i);var channel=node.channel();var settings=node.graphSettings();
            String clip=resolve(node.clipName(),clipResolver);
            if(clip.isEmpty())continue;
            var reference=switch(PoseReferenceSpace.require(node.blend(),"native layer "+node.graphLayer())) {
                case OVERRIDE -> RuntimePose.Reference.OVERRIDE;
                case BIND_ADDITIVE -> RuntimePose.Reference.BIND;
                case BASE_ADDITIVE -> RuntimePose.Reference.BASE;
                case CLIP_START_ADDITIVE -> RuntimePose.Reference.CLIP_START;
                case DELTA_ADDITIVE -> RuntimePose.Reference.DELTA;
            };
            boolean recoil="recoil".equals(node.graphLayer());
            boolean explicit=channel!=null&&channel.followSourceBone()!=null&&!channel.followSourceBone().isBlank();
            String mode=channel==null?"auto":channel.recoilArmMode();
            int followMode=recoil ? ("authored".equals(mode)?0:explicit?1:"follow".equals(mode)?3:2)
                    : explicit&&(reference==RuntimePose.Reference.BIND||reference==RuntimePose.Reference.BASE||reference==RuntimePose.Reference.DELTA)?1:0;
            String followSource=explicit?channel.followSourceBone():"tag_weapon";
            List<String> followTargets=explicit&&!channel.followTargetBones().isEmpty()?channel.followTargetBones():List.of("arms_root");
            boolean ammo="ammo_state".equals(node.graphLayer());
            var policy=new RuntimePose.Policy(settings==null?List.of():settings.boneMask(),
                    channel==null?List.of():channel.boneMask(),settings==null?List.of():settings.excludeBoneMask(),
                    ammo?"tag_mag_attach":"",ammo?List.of("j_mag1","j_mag2"):List.of(),followMode,
                    List.of("arms_root","LEFT_ARM","RIGHT_ARM"),followTargets,
                    ammo?safe(node.magazinePoseRoot()):"",followSource);
            layers.add(new RuntimePose.Layer(clip,"",update==null?node.timeSeconds():update.layerTime(i),
                    update==null?node.weight():update.layerWeight(i),reference,channel==null||channel.loop(),
                    "action".equals(node.graphLayer())&&!AmmoPoseLayerOwnership.preservesAmmoDuringAction(node.stateName(),channel),
                    ammo,"aim_grip".equals(node.graphLayer()),RuntimeBonePose.isStaticLayer(node),false,
                    resolve(node.pairedClipName(),clipResolver),update==null?node.pairedTimeSeconds():update.pairedTime(i),
                    update==null?node.pairedWeight():update.pairedWeight(i),List.of(),"",List.of(),List.of(),node.magazinePoseTime(),policy));
        }
        return new RuntimePose.Graph(resolve(graph.base().clipName(),clipResolver),"",
                update==null?graph.base().timeSeconds():update.baseTime(),layers);
    }
    private static String resolve(String name,UnaryOperator<String> resolver) {
        if(name==null||name.isBlank())return "";
        String resolved=resolver.apply(name);
        if(resolved==null||resolved.isBlank())throw new IllegalArgumentException("Missing native animation clip: "+name);
        return resolved;
    }
    private static String safe(String value){return value==null?"":value;}
}
