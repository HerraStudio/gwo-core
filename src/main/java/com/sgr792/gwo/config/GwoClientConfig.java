package com.sgr792.gwo.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GwoClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue TOGGLE_AIM;
    public static final ModConfigSpec.BooleanValue RENDER_WARMUP;
    public static final ModConfigSpec.BooleanValue WARMUP_CURRENT_GUN;
    public static final ModConfigSpec.BooleanValue WARMUP_HOTBAR_GUNS;
    public static final ModConfigSpec.BooleanValue WARMUP_OPTIONAL_ATTACHMENTS;
    public static final ModConfigSpec.BooleanValue WARMUP_SOUNDS;
    public static final ModConfigSpec.BooleanValue WARMUP_FX;
    public static final ModConfigSpec.BooleanValue FIRST_PERSON_BULLET_TRACER;
    public static final ModConfigSpec.BooleanValue PREPARE_MODULE_CACHE;
    public static final ModConfigSpec.BooleanValue PREPARE_MAGAZINE_ROOT;
    public static final ModConfigSpec.BooleanValue PREPARE_ANIMATION_CACHE;
    public static final ModConfigSpec.IntValue WARMUP_DELAY_TICKS;
    public static final ModConfigSpec.IntValue WARMUP_CACHE_BUDGET_MB;
    public static final ModConfigSpec.DoubleValue WARMUP_BUDGET_MS_PER_FRAME;
    public enum FlashlightQuality { LOW, MEDIUM, HIGH }
    public static final ModConfigSpec.BooleanValue FLASHLIGHT_ENABLED;
    public static final ModConfigSpec.EnumValue<FlashlightQuality> FLASHLIGHT_QUALITY;
    public static final ModConfigSpec.BooleanValue FLASHLIGHT_REMOTE_PLAYERS;
    public static final ModConfigSpec.BooleanValue FLASHLIGHT_DIAGNOSTICS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("controls");
        TOGGLE_AIM = builder.comment("Click to toggle aiming instead of holding the aim key.").define("toggle_aim", false);
        builder.pop();
        builder.push("render");
        RENDER_WARMUP = builder
                .comment("Preload gun render resources after a gun is selected.")
                .define("render_warmup", true);
        WARMUP_CURRENT_GUN = builder
                .comment("Preload the currently held gun and installed attachments.")
                .define("warmup_current_gun", true);
        WARMUP_HOTBAR_GUNS = builder
                .comment("Predictively preload GWO weapons in the hotbar before they are selected.")
                .define("warmup_hotbar_guns", true);
        WARMUP_OPTIONAL_ATTACHMENTS = builder
                .comment("Preload optional attachments not currently installed. Disable this to reduce background work.")
                .define("warmup_optional_attachments", false);
        WARMUP_SOUNDS = builder
                .comment("Preload gun and attachment sounds.")
                .define("warmup_sounds", true);
        WARMUP_FX = builder
                .comment("Preload muzzle flash, smoke, shell, and tracer effect resources.")
                .define("warmup_fx", true);
        FIRST_PERSON_BULLET_TRACER = builder
                .comment("Render bullet tracers fired by the local player in first person.")
                .define("first_person_bullet_tracer", true);
        WARMUP_DELAY_TICKS = builder
                .comment("Delay in client ticks before predictive render warmup starts.")
                .defineInRange("warmup_delay_ticks", 0, 0, 200);
        PREPARE_MODULE_CACHE = builder
                .comment("Avoid full NBT copies on module-cache hits. Disabled by default after repeated A/B instability; restart required.")
                .define("prepare_module_cache", false);
        PREPARE_MAGAZINE_ROOT = builder
                .comment("Read only the needed magazine root during visibility checks. Restart required.")
                .define("prepare_magazine_root", true);
        PREPARE_ANIMATION_CACHE = builder
                .comment("Reuse resolved animation sets by model and immutable definition identity. Restart required.")
                .define("prepare_animation_cache", true);
        WARMUP_CACHE_BUDGET_MB = builder
                .comment("Logical residency budget for predictively warmed weapons. Current and target weapons may exceed it.")
                .defineInRange("warmup_cache_budget_mb", 384, 64, 2048);
        WARMUP_BUDGET_MS_PER_FRAME = builder
                .comment("Maximum render warmup time budget per frame in milliseconds.")
                .defineInRange("warmup_budget_ms_per_frame", 2.0D, 0.1D, 10.0D);
        builder.pop();
        builder.push("flashlight");
        FLASHLIGHT_ENABLED = builder.comment("Render tactical flashlight illumination.").define("enabled", true);
        FLASHLIGHT_QUALITY = builder.comment("LOW: 8 shadow samples/2 lights; MEDIUM: 16/4; HIGH: 24/8.")
                .defineEnum("quality", FlashlightQuality.MEDIUM);
        FLASHLIGHT_REMOTE_PLAYERS = builder.comment("Include visible third-person and other players' held flashlights.")
                .define("remote_players", true);
        builder.pop();
        builder.push("debug");
        FLASHLIGHT_DIAGNOSTICS = builder.comment("Log flashlight frame state and asynchronous GPU timing. No pixel readback.")
                .define("flashlight", false);
        builder.pop();
        SPEC = builder.build();
    }

    private GwoClientConfig() {
    }

}
