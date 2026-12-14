package com.sgr792.gwo.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the center hit marker from coalesced server hit feedback. */
public final class HitMarkerHud {
    private static final ResourceLocation DAMAGE = texture("hit_center.png");
    private static final ResourceLocation SHAPE = texture("kill_stroke.png");
    private static final ResourceLocation SHAPE_HEADSHOT = texture("headshot_stroke.png");
    private static final ResourceLocation ARMOR = texture("plate_hit.png");
    private static final ResourceLocation ARMOR_BREAK = texture("plate_broken.png");
    private static final ResourceLocation HELMET = texture("helmet_hit.png");
    private static final ResourceLocation HELMET_BREAK = texture("helmet_broken.png");
    private static final ResourceLocation HELMET_HEAVY = texture("heavy_helmet_hit.png");
    private static final ResourceLocation HELMET_HEAVY_BREAK = texture("heavy_helmet_broken.png");
    private static final float HUD_SCALE = 0.60F;
    private static final float HEADSHOT_MARKER_SCALE = 0.72F;

    private static int feedbackType = -1;
    private static long startedNanos;
    private static long durationNanos;

    private HitMarkerHud() {
    }

    public static void show(int type) {
        feedbackType = type;
        startedNanos = System.nanoTime();
        durationNanos = switch (type) {
            case ModPayloads.HitFeedbackPayload.KILL,
                    ModPayloads.HitFeedbackPayload.HEADSHOT_KILL -> 260_000_000L;
            case ModPayloads.HitFeedbackPayload.ARMOR_BREAK,
                    ModPayloads.HitFeedbackPayload.HELMET_BREAK,
                    ModPayloads.HitFeedbackPayload.HELMET_HEAVY_BREAK -> 220_000_000L;
            default -> 170_000_000L;
        };
    }

    public static void render(GuiGraphics graphics) {
        if (graphics == null || feedbackType < 0 || durationNanos <= 0L) return;
        float progress = (System.nanoTime() - startedNanos) / (float) durationNanos;
        if (progress >= 1.0F) {
            clear();
            return;
        }
        float alpha = progress < 0.12F ? progress / 0.12F
                : 1.0F - smoothstep(0.58F, 1.0F, progress);
        float scale = 1.0F + 0.22F * (1.0F - smoothstep(0.0F, 0.3F, progress));
        float[] color = color(feedbackType);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(color[0], color[1], color[2], alpha);
        int x = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2;

        if (feedbackType == ModPayloads.HitFeedbackPayload.HEADSHOT
                || feedbackType == ModPayloads.HitFeedbackPayload.HEADSHOT_KILL) {
            drawBlades(graphics, SHAPE_HEADSHOT, x, y, scale * HEADSHOT_MARKER_SCALE);
        } else if (feedbackType == ModPayloads.HitFeedbackPayload.KILL) {
            drawBlades(graphics, SHAPE, x, y, scale);
        } else {
            int size = Math.max(10, Math.round(20.0F * HUD_SCALE * scale));
            graphics.blit(DAMAGE, x - size / 2, y - size / 2, size, size,
                    0, 0, 64, 64, 64, 64);
        }

        if (feedbackType == ModPayloads.HitFeedbackPayload.ARMOR
                || feedbackType == ModPayloads.HitFeedbackPayload.ARMOR_BREAK) {
            ResourceLocation icon = feedbackType == ModPayloads.HitFeedbackPayload.ARMOR_BREAK
                    ? ARMOR_BREAK : ARMOR;
            int iconSize = feedbackType == ModPayloads.HitFeedbackPayload.ARMOR_BREAK ? 7 : 6;
            graphics.blit(icon, x - iconSize / 2, y + 7, iconSize, iconSize,
                    0, 0, 64, 64, 64, 64);
        } else if (isHelmetFeedback(feedbackType)) {
            ResourceLocation icon = switch (feedbackType) {
                case ModPayloads.HitFeedbackPayload.HELMET -> HELMET;
                case ModPayloads.HitFeedbackPayload.HELMET_BREAK -> HELMET_BREAK;
                case ModPayloads.HitFeedbackPayload.HELMET_HEAVY -> HELMET_HEAVY;
                default -> HELMET_HEAVY_BREAK;
            };
            int iconSize = isHelmetBreak(feedbackType) ? 8 : 7;
            graphics.blit(icon, x - iconSize / 2, y + 7, iconSize, iconSize,
                    0, 0, 64, 64, 64, 64);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    public static void clear() {
        feedbackType = -1;
        startedNanos = 0L;
        durationNanos = 0L;
    }

    private static void drawBlades(GuiGraphics graphics, ResourceLocation texture,
                                   int x, int y, float scale) {
        int width = Math.max(3, Math.round(6.0F * HUD_SCALE * scale));
        int height = Math.max(12, Math.round(24.0F * HUD_SCALE * scale));
        for (int i = 0; i < 4; i++) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0.0F);
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(45.0F + i * 90.0F));
            graphics.blit(texture, -width / 2, 1, width, height,
                    0, 0, 32, 128, 32, 128);
            graphics.pose().popPose();
        }
    }

    private static float[] color(int type) {
        return switch (type) {
            case ModPayloads.HitFeedbackPayload.ARMOR,
                    ModPayloads.HitFeedbackPayload.ARMOR_BREAK,
                    ModPayloads.HitFeedbackPayload.HELMET,
                    ModPayloads.HitFeedbackPayload.HELMET_HEAVY,
                    ModPayloads.HitFeedbackPayload.HELMET_BREAK,
                    ModPayloads.HitFeedbackPayload.HELMET_HEAVY_BREAK -> new float[] {0.34F, 0.76F, 1.0F};
            case ModPayloads.HitFeedbackPayload.HEADSHOT -> new float[] {1.0F, 0.82F, 0.28F};
            case ModPayloads.HitFeedbackPayload.KILL,
                    ModPayloads.HitFeedbackPayload.HEADSHOT_KILL -> new float[] {1.0F, 0.22F, 0.18F};
            default -> new float[] {1.0F, 1.0F, 1.0F};
        };
    }

    private static boolean isHelmetFeedback(int type) {
        return type == ModPayloads.HitFeedbackPayload.HELMET
                || type == ModPayloads.HitFeedbackPayload.HELMET_HEAVY
                || type == ModPayloads.HitFeedbackPayload.HELMET_BREAK
                || type == ModPayloads.HitFeedbackPayload.HELMET_HEAVY_BREAK;
    }

    private static boolean isHelmetBreak(int type) {
        return type == ModPayloads.HitFeedbackPayload.HELMET_BREAK
                || type == ModPayloads.HitFeedbackPayload.HELMET_HEAVY_BREAK;
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, "textures/gui/hit_marker/" + name);
    }
}
