package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.render.context.PoseUpdate;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Render-thread coordinator: immutable structure is shared; numeric storage remains slot-private. */
public final class PoseStructureCoordinator {
    private static final List<PoseStructureCoordinator> LIVE = new ArrayList<>();
    private final GunDefinition definition; private final GunAnimationCache.AnimationSet animations;
    private final Object resource, texture, item, modules, arm, shader;
    private RuntimeAnimationSnapshot snapshot; private long generation;
    private RuntimePoseGraph.NumericBindings bindings;
    private long actionGen = Long.MIN_VALUE, variableGen, propertyGen, weaponGen, runtimeStateGen;
    private long memoryGen, pendingMemoryGen;
    private String baseClip = "";
    private int aimBucket, sprintBucket, actionBucket, emptyBucket, fireModeBucket;
    private int ammoCount = Integer.MIN_VALUE, capacityCount = Integer.MIN_VALUE;
    private int resolverCount, compileCount;
    private final int[] actionThresholds;
    private long pvg,ppg,pwg,prg; private int pab,psb,pap,peb,pfm,pammo,pcapacity; private String pbc;

    private PoseStructureCoordinator(GunDefinition d, GunAnimationCache.AnimationSet a, Object r, Object texture,
            Object item, Object m, Object arm, Object shader) {
        this.definition=d; this.animations=a; this.resource=r; this.texture=texture; this.item=item;
        this.modules=m; this.arm=arm; this.shader=shader;
        this.actionThresholds=compileActionThresholds(d==null?null:d.poseGraph());
    }
    public static PoseStructureCoordinator acquire(GunDefinition d, GunAnimationCache.AnimationSet a, Object r,
            Object texture, Object item, Object m, Object arm, Object shader) {
        for (int i=0;i<LIVE.size();i++){var c=LIVE.get(i);if (c.definition==d && c.animations==a && c.resource==r
                && java.util.Objects.equals(c.texture,texture) && java.util.Objects.equals(c.item,item)
                && java.util.Objects.equals(c.modules,m) && java.util.Objects.equals(c.arm,arm)
                && java.util.Objects.equals(c.shader,shader)) return c;}
        var c=new PoseStructureCoordinator(d,a,r,texture,item,m,arm,shader); LIVE.add(c); return c;
    }
    public RuntimeAnimationSnapshot prepare(RuntimeBaseSample base, ItemStack stack, float aim, float sprint,
            int fireMode) {
        return prepare(base,stack,aim,sprint,fireMode,0,0);
    }
    public RuntimeAnimationSnapshot prepareProduction(RuntimeBaseSample base, ItemStack stack, float aim, float sprint,
            int fireMode) {
        return prepare(base,stack,aim,sprint,fireMode,
                com.sgr792.gwo.client.camera.GunWeaponStatus.INSTANCE.poseStructuralStateGeneration(),
                com.sgr792.gwo.client.animation.RuntimeGunState.structuralGeneration());
    }
    RuntimeAnimationSnapshot prepare(RuntimeBaseSample base, ItemStack stack, float aim, float sprint,
            int fireMode, long wg, long rg) {
        int ammo=stack==null||stack.isEmpty()?-1:GunData.ammo(stack);
        int capacity=stack==null||stack.isEmpty()?-1:GunData.capacity(stack);
        boolean invalid=probe(base,aim,sprint,fireMode,wg,rg,ammo,capacity);
        if(invalid) compile(base,PoseConditionStateView.from(stack,definition),aim);
        return snapshot;
    }
    public RuntimeAnimationSnapshot prepareView(RuntimeBaseSample base,PoseConditionStateView view,float aim,float sprint,
            int fireMode,long wg,long rg) {
        int ammo=intState(view,"ammo",-1), capacity=intState(view,"capacity",-1);
        boolean invalid=probe(base,aim,sprint,fireMode,wg,rg,ammo,capacity);
        if(invalid)compile(base,view,aim);
        return snapshot;
    }
    private boolean probe(RuntimeBaseSample base,float aim,float sprint,int fireMode,long wg,long rg,
            int ammo,int capacity){
        var client=RuntimeGunClient.INSTANCE;
        long ag=client.animations().structuralGeneration(), vg=client.tasks().variables().structuralGeneration();
        long pg=client.properties().structuralGeneration();
        pendingMemoryGen = client.memory().revision();
        int ab=bucket(aim), sb=bucket(sprint), eb=base!=null&&base.empty()?1:0;
        String bc=base==null||base.clipName()==null?"":base.clipName();
        int ap=actionBucket(client.tasks().variables().getInt(RuntimeGunTasks.ACTION_PROGRESS,1000));
        boolean invalid=snapshot==null || !java.util.Objects.equals(bc,baseClip)
                || ag!=actionGen || vg!=variableGen || pg!=propertyGen || ab!=aimBucket
                || pendingMemoryGen!=memoryGen
                || wg!=weaponGen || rg!=runtimeStateGen || sb!=sprintBucket || ap!=actionBucket
                || eb!=emptyBucket || fireMode!=fireModeBucket || ammo!=ammoCount || capacity!=capacityCount
                || bindings!=null&&!bindings.sourcesCurrent(client.animations());
        pvg=vg;ppg=pg;pwg=wg;prg=rg;pab=ab;psb=sb;pap=ap;peb=eb;pfm=fireMode;
        pammo=ammo;pcapacity=capacity;pbc=bc;return invalid;
    }
    private void compile(RuntimeBaseSample base,PoseConditionStateView view,float aim){
            snapshot=RuntimeAnimationSnapshot.captureWithAimView(definition,animations,base,view,ignored->aim);
            bindings=RuntimePoseGraph.compileBindings(snapshot);
            actionGen=RuntimeGunClient.INSTANCE.animations().structuralGeneration(); variableGen=pvg; propertyGen=ppg;
            weaponGen=pwg; runtimeStateGen=prg;aimBucket=pab;sprintBucket=psb;actionBucket=pap;
            emptyBucket=peb;fireModeBucket=pfm;ammoCount=pammo;capacityCount=pcapacity;baseClip=pbc;
            generation++;resolverCount++;compileCount++;
            memoryGen=pendingMemoryGen;
    }
    public PoseUpdate refreshInto(PoseUpdate target, RuntimeBaseSample base, float aim, float recoil,
            float progress, Map<String,String> variables, PoseUpdate.LayerWriter writer) {
        return RuntimePoseGraph.refreshInto(bindings,target,definition,animations,base,aim,recoil,progress,variables,writer);
    }
    public long generation(){return generation;} public int resolverCount(){return resolverCount;}
    public RuntimeAnimationSnapshot snapshot(){return snapshot;}
    public int compileCount(){return compileCount;} public static void clear(){LIVE.clear();}
    public void release(){LIVE.remove(this);} public static int liveCount(){return LIVE.size();}
    private static int bucket(float v){return v<=0?0:v>=1?2:1;}
    private static int intState(PoseConditionStateView view,String key,int fallback) {
        if(view==null)return fallback;String value=view.gunStates().get(key);
        if(value==null||value.isBlank())return fallback;
        try{return Integer.parseInt(value);}catch(NumberFormatException ignored){return fallback;}
    }
    private int actionBucket(int value) {
        return actionBucket(actionThresholds,value);
    }
    static int actionBucket(int[] thresholds,int value) {
        int v=Math.clamp(value,0,1000), low=0, high=thresholds.length;
        while(low<high){int mid=(low+high)>>>1;if(v<thresholds[mid])high=mid;else low=mid+1;}
        return low;
    }
    static int[] compileActionThresholds(GunDefinition.PoseGraphSettings settings) {
        if(settings==null||settings.layers().isEmpty()) return new int[0];
        java.util.TreeSet<Integer> values=new java.util.TreeSet<>();
        for(var layer:settings.layers().values()) {
            int[] ramp=layer.actionProgressWeight(); if(ramp==null||ramp.length<4)continue;
            for(int t=1;t<=1000;t++) {
                boolean before=layer.actionProgressWeight(t-1)>0;
                boolean after=layer.actionProgressWeight(t)>0;
                if(before!=after) values.add(t);
            }
        }
        if(values.isEmpty())return new int[0];
        int[] result=new int[values.size()];int i=0;for(int v:values)result[i++]=v;return result;
    }
    public int layerCount(){return bindings==null?0:bindings.layerCount();}
}
