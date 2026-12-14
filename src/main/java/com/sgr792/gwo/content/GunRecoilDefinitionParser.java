package com.sgr792.gwo.content;

import static com.sgr792.gwo.content.GunJsonValues.*;

import com.google.gson.JsonObject;

/** Parses recoil configuration while preserving the public {@link GunDefinition} API. */
final class GunRecoilDefinitionParser {
    private GunRecoilDefinitionParser() {
    }

    static GunDefinition.RecoilSettings parse(JsonObject json) {
        JsonObject object = object(json, "recoil");
        float blendStart = decimal(object, "blend_start", 0.15F, 0.0F, 1.0F);
        float blendEnd = decimal(object, "blend_end", 0.95F, 0.0F, 1.0F);
        if (blendEnd <= blendStart) {
            throw new IllegalArgumentException("recoil.blend_end must be greater than recoil.blend_start");
        }
        String blendCurve = string(object, "blend_curve", "smoothstep").trim().toLowerCase();
        if (!blendCurve.equals("smoothstep") && !blendCurve.equals("linear")) {
            throw new IllegalArgumentException("recoil.blend_curve must be smoothstep or linear");
        }
        return new GunDefinition.RecoilSettings(
                booleanValue(object, "enabled", true),
                booleanValue(object, "auto_recovery", true),
                blendStart,
                blendEnd,
                blendCurve,
                object.has("recovery_delay_ms")
                        ? integer(object, "recovery_delay_ms", 100, 0, 5000) : -1,
                integer(object, "recovery_duration_ms", 0, 0, 5000),
                recoilProfile(object(object, "hip"), defaultHipRecoilProfile()),
                recoilProfile(object(object, "ads"), defaultAdsRecoilProfile()));
    }

    private static GunDefinition.RecoilProfile recoilProfile(
            JsonObject object,
            GunDefinition.RecoilProfile fallback) {
        float vertical = decimal(object, "vertical", 1.0F, 0.0F, 10.0F);
        float horizontal = decimal(object, "horizontal", 1.0F, 0.0F, 10.0F);
        float modelBack = decimal(object, "model_back", 1.0F, 0.0F, 10.0F);
        float randomness = decimal(object, "randomness", 1.0F, 0.0F, 10.0F);
        float recovery = decimal(object, "recovery", 1.0F, 0.1F, 4.0F);
        // Keep legacy recovery as the fallback, but let model settling be tuned without
        // changing camera control or recoil heat. The runtime consumes these spring fields.
        float modelRecovery = decimal(object, "model_recovery", recovery, 0.1F, 4.0F);
        float recoverySquared = modelRecovery * modelRecovery;
        return new GunDefinition.RecoilProfile(
                fallback.impulseZ(),
                fallback.leverArmY() * vertical,
                fallback.randomPitch() * vertical * randomness,
                fallback.randomYaw() * horizontal * randomness,
                fallback.randomStart(),
                fallback.randomXChangeRate(),
                fallback.randomYChangeRate(),
                fallback.modelBack() * modelBack,
                fallback.modelRotate(),
                fallback.rootTranslationScale(),
                fallback.springStiffness() * recoverySquared,
                fallback.springDampingKick() * modelRecovery,
                fallback.springDampingReturn() * modelRecovery,
                fallback.cameraImpactScale(),
                fallback.cameraDirectImpulseScale() * vertical,
                fallback.cameraRandomScale(),
                fallback.cameraShakeRoll() * randomness,
                fallback.cameraShakeScale(),
                fallback.cameraControlSpeed() * recovery,
                fallback.heatRecovery() * recovery,
                fallback.stableShots(),
                fallback.defaultStable(),
                decimal(object, "model_pitch_degrees", 0.0F, 0.0F, 5.0F),
                decimal(object, "sustained_vertical_fraction", 0.35F, 0.0F, 1.0F),
                decimal(object, "model_shake_degrees", 0.0F, 0.0F, 5.0F));
    }

    private static GunDefinition.RecoilProfile defaultHipRecoilProfile() {
        return new GunDefinition.RecoilProfile(
                19.8F, 1.72F, 48.53F, 13.63F, 0.2F, 0.5F, 0.5F,
                1.5F, 0.5F, 0.25F, 1000.0F, 33.75F, 67.5F,
                0.0088F, 0.6F, 0.001F, 115.0F, 1.0F, 0.8F, 0.082F, 10.0F, 0.0F, 0.0F, 0.35F, 0.0F);
    }

    private static GunDefinition.RecoilProfile defaultAdsRecoilProfile() {
        return new GunDefinition.RecoilProfile(
                19.8F, 0.172F, 5.1F, 2.05F, 0.2F, 0.5F, 0.5F,
                0.9F, 0.5F, 0.25F, 2000.0F, 42.19F, 84.38F,
                0.015F, 1.0F, 0.051F, 115.0F, 1.0F, 0.8F, 0.082F, 10.0F, 0.0F, 0.0F, 0.35F, 0.0F);
    }


    private static float decimal(JsonObject json, String key, float fallback, float min, float max) {
        if (json.has(key) && (!json.get(key).isJsonPrimitive()
                || !json.get(key).getAsJsonPrimitive().isNumber())) {
            throw new IllegalArgumentException(key + " must be a finite number");
        }
        float value = json.has(key) ? json.get(key).getAsFloat() : fallback;
        if (!Float.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        }
        return value;
    }
}
