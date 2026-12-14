package com.sgr792.gwo.media;
import java.io.IOException;
import java.util.List;

/** Opaque playback instance. Exposes controls, never sampled bones or tracks. */
public interface RuntimePose extends AutoCloseable {
    default void configureCharm(byte[] settings) throws IOException { throw new IOException("Native charm unavailable"); }
    default void charmFrom(RuntimePose source) throws IOException { charmFrom(source,null); }
    default void charmFrom(RuntimePose source,float[] correction) throws IOException { if(source!=null)throw new IOException("Native charm composition unavailable"); }
    default void advanceCharm(float[] driver, float[] collisionMotion, long frame, long nanos, boolean paused, int iterations) throws IOException {
        throw new IOException("Native charm unavailable");
    }
    /** Fixed target-authored j_hybrid_scope pivot; no caller-selected skeleton transform. */
    default void hybridFlip(int axis, float radians) throws IOException {
        if (radians != 0) throw new IOException("Native hybrid flip unavailable");
    }
    record IdleSample(float time, float weight) {
        public IdleSample {
            if (!Float.isFinite(time) || time < 0 || !Float.isFinite(weight) || weight < 0 || weight > 1)
                throw new IllegalArgumentException("Invalid native idle state");
        }
    }
    default IdleSample activeIdle(float gameTime, boolean busy) throws IOException {
        throw new IOException("Native active idle clock unavailable");
    }
    record ArmAnchor(RuntimePose source,String bone,float[] root) {
        public ArmAnchor {
            if(source==null||bone==null||bone.length()>1024||bone.indexOf('\0')>=0||root==null||root.length!=16)
                throw new IllegalArgumentException("Invalid arm anchor");
            root=root.clone();
            for(float value:root)if(!Float.isFinite(value))throw new IllegalArgumentException("Invalid arm anchor root");
            if(root[3]!=0||root[7]!=0||root[11]!=0||root[15]!=1)throw new IllegalArgumentException("Non-affine arm anchor");
        }
        @Override public float[] root(){return root.clone();}
    }
    record ArmInput(RuntimePose source, Arm arm, float[] root, boolean bindSource,ArmAnchor fallback,ArmAnchor followTarget) {
        public ArmInput(RuntimePose source,Arm arm,float[] root,boolean bindSource){this(source,arm,root,bindSource,null,null);}
        public ArmInput {
            if (source == null || arm == null || root == null || root.length != 16)
                throw new IllegalArgumentException("Invalid native arm input");
            root = root.clone();
            for (float value : root) if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid arm root");
            if (root[3] != 0 || root[7] != 0 || root[11] != 0 || root[15] != 1)
                throw new IllegalArgumentException("Arm root must be affine");
        }
        @Override public float[] root() { return root.clone(); }
    }
    default void prepareArms(ArmInput left, ArmInput right) throws IOException {
        throw new IOException("Native module arm composition unavailable");
    }
    record Arm(String holder, String follow, String clip, String pairedClip, float time,
               float pairedTime, float pairedWeight, float blendTicks, boolean loop) {
        public Arm {
            holder = holder == null ? "" : holder; follow = follow == null ? "" : follow;
            clip = clip == null ? "" : clip; pairedClip = pairedClip == null ? "" : pairedClip;
            for (String name : List.of(holder, follow, clip, pairedClip))
                if (name.length() > 1024 || name.indexOf('\0') >= 0) throw new IllegalArgumentException("Invalid arm name");
            for (float value : new float[]{time, pairedTime, pairedWeight, blendTicks})
                if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid arm value");
            if (pairedWeight > 1 || blendTicks > 1200) throw new IllegalArgumentException("Invalid arm blend");
        }
    }
    /** Keep composed handoff state in this weapon owner; no bone results are returned. */
    default void prepareArms(RuntimePose source, Arm left, Arm right) throws IOException {
        throw new IOException("Native arm composition unavailable");
    }
    record MovementRule(String bone, float distance) {
        public MovementRule {
            if (bone == null || bone.isBlank() || !Float.isFinite(distance) || distance <= 0)
                throw new IllegalArgumentException("Invalid movement visibility rule");
        }
    }
    /** Rendering-only policy: no visibility result or sampled transform is returned. */
    default void movementVisibility(java.util.List<MovementRule> rules) throws IOException {
        if (!rules.isEmpty()) throw new IOException("Native movement visibility unavailable");
    }
    /** Fixed camera endpoints only; no caller-selected bone or sample time. */
    record CameraAnchor(float[] global, float[] bind) {
        public CameraAnchor {
            if (global == null || bind == null || global.length != 16 || bind.length != 16)
                throw new IllegalArgumentException("Invalid camera matrix");
            global = global.clone(); bind = bind.clone();
            for (float value : global) if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid camera value");
            for (float value : bind) if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid camera value");
        }
        @Override public float[] global() { return global.clone(); }
        @Override public float[] bind() { return bind.clone(); }
    }
    record CameraAnchors(CameraAnchor view, CameraAnchor camera) {}
    default CameraAnchors cameraAnchors() throws IOException { throw new IOException("Native camera endpoints unavailable"); }
    /** Fixed semantic roles, not arbitrary skeleton names. Ordinals are part of the native ABI. */
    enum Marker {
        MUZZLE("tag_flash"),
        BRASS("tag_brass"),
        BARREL("tag_barrel_attach"),
        BIPOD("tag_bipod_attach"),
        GRIP("tag_grip_attach"),
        GUARD("tag_guard_attach"),
        LASER_MOUNT("tag_laser_attach"),
        MAGAZINE("tag_mag_attach"),
        PISTOL_GRIP("tag_pistolgrip_attach"),
        RACK("tag_rack_attach"),
        RAIL("tag_rail_attach"),
        STOCK("tag_stock_attach"),
        TRIGGER("tag_trigger_attach"),
        RETICLE("tag_reticle_attach"),
        RETICLE_SECOND("tag_reticle_attach2"),
        LASER("tag_laser"),
        COSMETIC("tag_cosmetic"),
        ALIGN_GUN("tag_align_gun"),
        WEAPON_FOCUS("tag_weapon_focus"),
        WEAPON("tag_weapon"),
        ADS("tag_ads"),
        SILENCER("tag_silencer"),
        OPTICAL_PLANE("tag_lense"),
        RETICLE_DEPTH("tag_reticle_depth"),
        SECOND_OPTICAL_PLANE("tag_glass_ads2"),
        SECOND_OPTICAL_DEPTH("tag_glass_hip2"),
        SCOPE("tag_scope"), HOLOGRAPHIC("tag_holo"), REFLEX("tag_reflex"),
        ACOG_SECOND("tag_acog_2"), HYBRID("tag_hybrid"), FOLDING_GRIP("tag_folding_grip"), SLING("tag_sling"), BELT_LINK_EJECTION("j_cover"), DISPLAY_ROOT("root");
        private final String boneName;
        Marker(String boneName) { this.boneName = boneName; }
        public String boneName() { return boneName; }
    }
    record MarkerAnchor(float[] global, float[] bind) {
        public MarkerAnchor {
            CameraAnchor checked = new CameraAnchor(global, bind);
            global = checked.global(); bind = checked.bind();
        }
        @Override public float[] global() { return global.clone(); }
        @Override public float[] bind() { return bind.clone(); }
    }
    default MarkerAnchor marker(Marker role) throws IOException { throw new IOException("Native marker capability unavailable"); }
    /** Signed target cartridge slots only; never a general bone query. */
    default MarkerAnchor cartridge(String name)throws IOException {throw new IOException("Native cartridge capability unavailable");}
    enum Reference { OVERRIDE, BIND, BASE, CLIP_START, DELTA }
    record MaskBone(String name, boolean descendants) {}
    record Policy(List<String> graphInclude, List<String> channelInclude, List<String> exclude,
                  String excludedAncestor, List<String> exceptAncestors, int followMode,
                  List<String> motionBones, List<String> followTargets, String alternateRoot, String followSource) {
        public Policy {
            graphInclude=List.copyOf(graphInclude);channelInclude=List.copyOf(channelInclude);exclude=List.copyOf(exclude);
            exceptAncestors=List.copyOf(exceptAncestors);motionBones=List.copyOf(motionBones);followTargets=List.copyOf(followTargets);
            if(followMode<0||followMode>3)throw new IllegalArgumentException("Invalid native follow policy");
        }
    }
    record Layer(String clip, String channel, float time, float weight, Reference reference,
                 boolean loop, boolean actionOwnsAmmo, boolean ammoState, boolean stableFollowBase,
                 boolean staticLayer, boolean useTransition, String pairedClip, float pairedTime,
                 float pairedWeight, List<MaskBone> mask, String followSource, List<MaskBone> followMask,
                 List<MaskBone> alternateTimeMask, float alternateTime, Policy policy) {
        public Layer(String clip, String channel, float time, float weight, Reference reference,
                     boolean loop, boolean actionOwnsAmmo, boolean ammoState, boolean stableFollowBase,
                     boolean staticLayer, boolean useTransition, String pairedClip, float pairedTime,
                     float pairedWeight, List<MaskBone> mask, String followSource, List<MaskBone> followMask,
                     List<MaskBone> alternateTimeMask, float alternateTime) {
            this(clip,channel,time,weight,reference,loop,actionOwnsAmmo,ammoState,stableFollowBase,staticLayer,
                    useTransition,pairedClip,pairedTime,pairedWeight,mask,followSource,followMask,alternateTimeMask,alternateTime,null);
        }
        public Layer {
            mask=List.copyOf(mask);followMask=List.copyOf(followMask);alternateTimeMask=List.copyOf(alternateTimeMask);
        }
    }
    record Graph(String baseClip, String baseChannel, float baseTime, List<Layer> layers) {
        public Graph { layers=List.copyOf(layers); }
    }
    /** Playback status for Lua events. Contains no sampled pose or animation keys. */
    record State(String clip, String previousClip, float time, float commandTime, float progress,
                 float previousTime, float previousWeight, boolean finished, boolean queued, long revision, long token) {}
    enum ChannelControl { CLEAR, DISCARD_QUEUE, PAUSE, RESUME }
    default void configure(Graph graph) throws IOException {throw new IOException("Native pose graph unavailable");}
    default void playChannel(String channel,String clip,float duration,float speed,float start,float blend,
                             boolean loop,boolean keepLast,boolean resetOvershoot,boolean append,
                             boolean sprint,boolean grounded) throws IOException {
        playChannel(channel,clip,duration,speed,start,blend,loop,keepLast,resetOvershoot,append,sprint,grounded,0);
    }
    default void playChannel(String channel,String clip,float duration,float speed,float start,float blend,
                             boolean loop,boolean keepLast,boolean resetOvershoot,boolean append,
                             boolean sprint,boolean grounded,long token) throws IOException {throw new IOException("Native pose channels unavailable");}
    default void controlChannel(String channel,ChannelControl control,boolean sprint,boolean grounded) throws IOException {throw new IOException("Native pose channels unavailable");}
    default State channelState(String channel,boolean tick) throws IOException {throw new IOException("Native pose channels unavailable");}
    void play(String clip,float duration,float speed,float start,float blend,
              boolean loop,boolean keepLast,boolean resetOvershoot,boolean append) throws IOException;
    void advance(boolean tick,boolean sprint,boolean grounded) throws IOException;
    void paused(boolean paused) throws IOException;
    @Override void close() throws IOException;
}
