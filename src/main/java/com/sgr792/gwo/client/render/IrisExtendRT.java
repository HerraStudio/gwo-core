package com.sgr792.gwo.client.render;

import java.nio.ByteBuffer;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL44;

public final class IrisExtendRT {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static int textureId = -1;
    public static int attachmentLayoutLocation = -1;
    public static int lastUsingFbo = -1;
    public static boolean dirty;
    public static int[] attachments;
    private static int lastWidth;
    private static int lastHeight;

    private IrisExtendRT() {}

    public static void updateAttachmentLayout(int location) {
        if (location == -1) {
            attachments = null;
        } else {
            attachments = new int[location + 1];
            for (int i = 0; i <= location; i++) {
                attachments[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
            }
        }
        attachmentLayoutLocation = location;
        LOGGER.debug("gwo Iris muzzle attachment layout updated: {}", location);
    }

    public static void setUpDrawBuffers() {
        if (attachments == null || textureId == -1) {
            return;
        }
        GL32C.glDrawBuffers(attachments);
        dirty = true;
    }

    public static void clearMuzzleTexture() {
        if (dirty && lastUsingFbo != -1 && textureId != -1 && attachmentLayoutLocation != -1) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, lastUsingFbo);
            GL30.glClearBufferfv(GL30.GL_COLOR, attachmentLayoutLocation, new float[]{0.0F, 0.0F, 0.0F, 0.0F});
            dirty = false;
        }
    }

    public static void preFrameCheck(int expectedWidth, int expectedHeight) {
        if (attachmentLayoutLocation == -1) {
            return;
        }
        if (expectedWidth == lastWidth && expectedHeight == lastHeight) {
            return;
        }
        if (lastUsingFbo != -1) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, lastUsingFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,
                    GL30.GL_COLOR_ATTACHMENT0 + attachmentLayoutLocation, GL11.GL_TEXTURE_2D, 0, 0);
            lastUsingFbo = -1;
        }
        if (textureId != -1) {
            GL11.glDeleteTextures(textureId);
            textureId = -1;
        }
        textureId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, expectedWidth, expectedHeight, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL44.glClearTexImage(textureId, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        lastWidth = expectedWidth;
        lastHeight = expectedHeight;
    }

    public static void ensureMuzzleAttachment() {
        if (attachmentLayoutLocation == -1 || textureId == -1) {
            return;
        }
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            lastUsingFbo = -1;
            return;
        }
        int fbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int attachment = GL30.GL_COLOR_ATTACHMENT0 + attachmentLayoutLocation;
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_FRAMEBUFFER, attachment,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        if (type != GL11.GL_NONE) {
            lastUsingFbo = fbo;
            return;
        }
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, textureId, 0);
        lastUsingFbo = fbo;
    }
}
