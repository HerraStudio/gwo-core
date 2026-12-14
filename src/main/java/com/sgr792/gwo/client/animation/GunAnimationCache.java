package com.sgr792.gwo.client.animation;
import java.util.Map;
import java.util.TreeMap;
import org.joml.Quaternionf;

public final class GunAnimationCache {
    private static final AnimationSet EMPTY = new AnimationSet(Map.of());

    private GunAnimationCache() {}

    public static AnimationSet empty() {
        return EMPTY;
    }

    public record AnimationSet(Map<String, Clip> clips) {
        public Clip clip(String name) {
            if (name != null && clips.containsKey(name)) {

                return clips.get(name);
            }
            if (clips.containsKey("idle")) {

                return clips.get("idle");
            }

            return null;
        }

        public Clip exactClip(String name) {
            if (name != null && clips.containsKey(name)) {

                return clips.get(name);
            }

            return null;
        }

        public boolean isEmpty() {
            return clips.isEmpty();
        }
    }

    public record NativeClipSource(com.sgr792.gwo.media.MediaArchive archive,String path,String bank,String clip) {}
    public record Clip(float length, boolean loop, Map<String, BoneAnimation> bones, boolean nativeOnly,NativeClipSource nativeSource) {
        public Clip(float length,boolean loop,Map<String,BoneAnimation> bones,boolean nativeOnly){this(length,loop,bones,nativeOnly,null);}
        public Clip(float length,boolean loop,Map<String,BoneAnimation> bones){this(length,loop,bones,false);}
        public Clip {
            bones = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(bones));
        }
        public BoneTransform bone(String name, float timeSeconds) {
            requireCpuSampling();
            BoneAnimation animation = bones.get(name);
            return animation == null ? BoneTransform.IDENTITY : animation.sample(sampleTime(timeSeconds));
        }

        public BoneTransform bone(String name, float timeSeconds, boolean loopOverride) {
            requireCpuSampling();
            BoneAnimation animation = bones.get(name);
            return animation == null ? BoneTransform.IDENTITY
                    : animation.sample(sampleTime(timeSeconds, loopOverride));
        }

        public boolean boneInto(String name, float timeSeconds, MutableBoneTransform target) {
            return boneInto(name, timeSeconds, target, loop);
        }

        public boolean boneInto(String name, float timeSeconds, MutableBoneTransform target, boolean loopOverride) {
            requireCpuSampling();
            BoneAnimation animation = bones.get(name);
            if (animation == null) {
                target.identity();
                return false;
            }
            animation.sampleInto(sampleTime(timeSeconds, loopOverride), target);
            return true;
        }

        private void requireCpuSampling(){
            if(nativeOnly)throw new IllegalStateException("Protected clips require native pose rendering; CPU sampling is unavailable");
        }
        private float sampleTime(float timeSeconds) {
            return sampleTime(timeSeconds, loop);
        }

        float sampleTime(float timeSeconds, boolean loopOverride) {
            if (length <= 0.0F) return 0.0F;
            if (loopOverride) return timeSeconds % length;
            return Math.min(timeSeconds, length);
        }
    }

    public record BoneAnimation(Track position, Track rotation, Track scale,
                                boolean positionAnimated, boolean rotationAnimated, boolean scaleAnimated) {
        public BoneAnimation {
            if (rotationAnimated && rotation != null) {
                rotation = rotation.asQuaternionTrack();
            }
        }

        public BoneTransform sample(float timeSeconds) {
            return new BoneTransform(
                    position.sample(timeSeconds),
                    rotation.sample(timeSeconds),
                    scale.sample(timeSeconds),
                    positionAnimated,
                    rotationAnimated,
                    scaleAnimated);
        }

        public void sampleInto(float timeSeconds, MutableBoneTransform target) {
            if (positionAnimated) {
                position.sampleInto(timeSeconds, target.position);
            } else {
                target.position[0] = 0.0F;
                target.position[1] = 0.0F;
                target.position[2] = 0.0F;
            }
            if (rotationAnimated) {
                rotation.sampleInto(timeSeconds, target.rotation);
            } else {
                target.rotation[0] = 0.0F;
                target.rotation[1] = 0.0F;
                target.rotation[2] = 0.0F;
                target.rotation[3] = 1.0F;
            }
            if (scaleAnimated) {
                scale.sampleInto(timeSeconds, target.scale);
            } else {
                target.scale[0] = 1.0F;
                target.scale[1] = 1.0F;
                target.scale[2] = 1.0F;
            }
            target.positionAnimated = positionAnimated;
            target.rotationAnimated = rotationAnimated;
            target.scaleAnimated = scaleAnimated;
        }

        public boolean timeVarying() {
            return positionAnimated && position != null && position.timeVarying()
                    || rotationAnimated && rotation != null && rotation.timeVarying()
                    || scaleAnimated && scale != null && scale.timeVarying();
        }
    }

    public static class Track {
        private final TreeMap<Float, float[]> keyframes;
        private final float[] times;
        private final float[][] values;
        private final boolean normalizedQuaternionValues;
        private final boolean timeVarying;
        private int lastIndex;

        public Track(TreeMap<Float, float[]> keyframes) {
            this(keyframes, false);
        }

        private Track(TreeMap<Float, float[]> keyframes, boolean normalizedQuaternionValues) {
            this.keyframes = keyframes;
            this.normalizedQuaternionValues = normalizedQuaternionValues;
            this.times = new float[keyframes.size()];
            this.values = new float[keyframes.size()][];
            int index = 0;
            for (Map.Entry<Float, float[]> entry : keyframes.entrySet()) {
                this.times[index] = entry.getKey();
                this.values[index] = entry.getValue();
                index++;
            }
            this.timeVarying = valuesVary(this.values);
        }

        protected Track asQuaternionTrack() {
            if (normalizedQuaternionValues || keyframes.isEmpty()) return this;
            TreeMap<Float, float[]> normalized = new TreeMap<>();
            for (Map.Entry<Float, float[]> entry : keyframes.entrySet()) {
                float[] source = entry.getValue();
                if (source == null || source.length < 4) return this;
                float length = (float) Math.sqrt(source[0] * source[0] + source[1] * source[1]
                        + source[2] * source[2] + source[3] * source[3]);
                if (!Float.isFinite(length) || length <= 1.0E-6F) return this;
                float[] value = source.clone();
                value[0] /= length;
                value[1] /= length;
                value[2] /= length;
                value[3] /= length;
                normalized.put(entry.getKey(), value);
            }
            return new Track(normalized, true);
        }

        boolean singleKey() {
            return getClass() == Track.class && times.length == 1;
        }

        public TreeMap<Float, float[]> keyframes() {
            return keyframes;
        }

        public boolean timeVarying() {
            return timeVarying;
        }

        public boolean hasAuthoredMotion(boolean quaternion) {
            if(keyframes.isEmpty())return false;
            float[] first=keyframes.firstEntry().getValue();
            for(float[] next:keyframes.values()){
                float sign=1;
                if(quaternion){float dot=0;for(int i=0;i<4;i++)dot+=first[i]*next[i];if(dot<0)sign=-1;}
                for(int i=0;i<first.length;i++)if(Math.abs(first[i]-sign*next[i])>0.00001F)return true;
            }
            return false;
        }

        private static boolean valuesVary(float[][] values) {
            if (values == null || values.length <= 1) return false;
            float[] first = values[0];
            for (int i = 1; i < values.length; i++) {
                float[] next = values[i];
                if (first == next) continue;
                if (first == null || next == null || first.length != next.length) return true;
                for (int component = 0; component < first.length; component++) {
                    if (Float.floatToIntBits(first[component]) != Float.floatToIntBits(next[component])) {
                        return true;
                    }
                }
            }
            return false;
        }

        public float[] sample(float timeSeconds) {
            int floor = floorIndex(timeSeconds);
            if (floor < 0) return values[0];
            int ceil = floor + 1;
            if (ceil >= times.length || times[floor] == times[ceil]) return values[floor];
            float amount = (timeSeconds - times[floor]) / (times[ceil] - times[floor]);
            float[] a = values[floor];
            float[] b = values[ceil];
            if (a.length >= 4 && b.length >= 4) {
                Quaternionf rotation = new Quaternionf(a[0], a[1], a[2], a[3]);
                Quaternionf next = new Quaternionf(b[0], b[1], b[2], b[3]);
                if (!normalizedQuaternionValues) {
                    rotation.normalize();
                    next.normalize();
                }
                rotation.slerp(next, amount);
                return new float[] {rotation.x, rotation.y, rotation.z, rotation.w};
            }
            int components = Math.min(a.length, b.length);
            float[] result = new float[components];
            for (int i = 0; i < components; i++) {
                result[i] = lerp(a[i], b[i], amount);
            }
            return result;
        }

        public void sampleInto(float timeSeconds, float[] target) {
            float[] value;
            int floor = floorIndex(timeSeconds);
            if (floor < 0) {
                value = values[0];
                System.arraycopy(value, 0, target, 0, Math.min(value.length, target.length));
                return;
            }
            int ceil = floor + 1;
            if (ceil >= times.length || times[floor] == times[ceil]) {
                value = values[floor];
                System.arraycopy(value, 0, target, 0, Math.min(value.length, target.length));
                return;
            }
            float amount = (timeSeconds - times[floor]) / (times[ceil] - times[floor]);
            float[] a = values[floor];
            float[] b = values[ceil];
            if (a.length >= 4 && b.length >= 4 && target.length >= 4) {
                slerp(a, b, amount, target, normalizedQuaternionValues);
                return;
            }
            int components = Math.min(Math.min(a.length, b.length), target.length);
            for (int i = 0; i < components; i++) {
                target[i] = lerp(a[i], b[i], amount);
            }
        }

        private int floorIndex(float timeSeconds) {
            if (times.length == 0) return -1;
            if (timeSeconds < times[0]) {
                lastIndex = 0;
                return -1;
            }
            int last = times.length - 1;
            if (timeSeconds >= times[last]) {
                lastIndex = last;
                return last;
            }
            int cursor = Math.min(Math.max(lastIndex, 0), last - 1);
            if (times[cursor] <= timeSeconds && timeSeconds < times[cursor + 1]) {
                return cursor;
            }
            if (timeSeconds >= times[cursor]) {
                while (cursor + 1 < times.length && timeSeconds >= times[cursor + 1]) {
                    cursor++;
                }
                lastIndex = Math.min(cursor, last);
                return cursor;
            }
            while (cursor > 0 && timeSeconds < times[cursor]) {
                cursor--;
            }
            if (times[cursor] <= timeSeconds) {
                lastIndex = cursor;
                return cursor;
            }
            lastIndex = 0;
            return -1;
        }

        private static float lerp(float a, float b, float amount) {
            return a + (b - a) * amount;
        }

        private static void slerp(float[] a, float[] b, float amount, float[] target,
                                  boolean normalizedInputs) {
            float ax = a[0];
            float ay = a[1];
            float az = a[2];
            float aw = a[3];
            float bx = b[0];
            float by = b[1];
            float bz = b[2];
            float bw = b[3];
            if (!normalizedInputs) {
                float aLen = (float) Math.sqrt(ax * ax + ay * ay + az * az + aw * aw);
                if (aLen > 1.0E-6F) {
                    ax /= aLen;
                    ay /= aLen;
                    az /= aLen;
                    aw /= aLen;
                }
                float bLen = (float) Math.sqrt(bx * bx + by * by + bz * bz + bw * bw);
                if (bLen > 1.0E-6F) {
                    bx /= bLen;
                    by /= bLen;
                    bz /= bLen;
                    bw /= bLen;
                }
            }
            float dot = ax * bx + ay * by + az * bz + aw * bw;
            if (dot < 0.0F) {
                dot = -dot;
                bx = -bx;
                by = -by;
                bz = -bz;
                bw = -bw;
            }
            float scale0;
            float scale1;
            if (1.0F - dot > 1.0E-5F) {
                double theta = Math.acos(Math.min(1.0F, dot));
                double sinTheta = Math.sin(theta);
                scale0 = (float) (Math.sin((1.0F - amount) * theta) / sinTheta);
                scale1 = (float) (Math.sin(amount * theta) / sinTheta);
            } else {
                scale0 = 1.0F - amount;
                scale1 = amount;
            }
            target[0] = scale0 * ax + scale1 * bx;
            target[1] = scale0 * ay + scale1 * by;
            target[2] = scale0 * az + scale1 * bz;
            target[3] = scale0 * aw + scale1 * bw;
            float len = (float) Math.sqrt(target[0] * target[0] + target[1] * target[1]
                    + target[2] * target[2] + target[3] * target[3]);
            if (len > 1.0E-6F) {
                target[0] /= len;
                target[1] /= len;
                target[2] /= len;
                target[3] /= len;
            }
        }
    }

    public record BoneTransform(float[] position, float[] rotation, float[] scale,
                                boolean positionAnimated, boolean rotationAnimated, boolean scaleAnimated) {
        private static final BoneTransform IDENTITY = new BoneTransform(
                new float[] {0.0F, 0.0F, 0.0F},
                new float[] {0.0F, 0.0F, 0.0F, 1.0F},
                new float[] {1.0F, 1.0F, 1.0F},
                false,
                false,
                false);

        public boolean isIdentity() {
            return !positionAnimated && !rotationAnimated && !scaleAnimated;
        }
    }

    public static final class MutableBoneTransform {
        public final float[] position = new float[] {0.0F, 0.0F, 0.0F};
        public final float[] rotation = new float[] {0.0F, 0.0F, 0.0F, 1.0F};
        public final float[] scale = new float[] {1.0F, 1.0F, 1.0F};
        public boolean positionAnimated;
        public boolean rotationAnimated;
        public boolean scaleAnimated;

        public void identity() {
            position[0] = 0.0F;
            position[1] = 0.0F;
            position[2] = 0.0F;
            rotation[0] = 0.0F;
            rotation[1] = 0.0F;
            rotation[2] = 0.0F;
            rotation[3] = 1.0F;
            scale[0] = 1.0F;
            scale[1] = 1.0F;
            scale[2] = 1.0F;
            positionAnimated = false;
            rotationAnimated = false;
            scaleAnimated = false;
        }
    }
}
