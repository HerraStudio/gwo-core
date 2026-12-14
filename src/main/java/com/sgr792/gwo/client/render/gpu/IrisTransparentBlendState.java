package com.sgr792.gwo.client.render.gpu;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBDrawBuffersBlend;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL40;

/**
 * Isolates an Iris transparent draw from encoded auxiliary G-buffers. The primary color output
 * keeps normal alpha blending, while normals, specular data and material flags are left untouched.
 * Those encoded values cannot be interpolated like colors without producing invalid deferred data.
 */
final class IrisTransparentBlendState {
    private IrisTransparentBlendState() {}

    static Scope begin() {
        return begin(false);
    }

    static Scope begin(boolean gunEmission) {
        return begin(gunEmission, true, true);
    }

    static Scope beginEmissionOnly(boolean transparent) {
        return begin(true, false, transparent);
    }

    private static Scope begin(boolean gunEmission, boolean isolateGlass, boolean transparent) {
        int emissionIndex = gunEmission
                ? com.sgr792.gwo.client.render.IrisExtendRT.attachmentLayoutLocation : -1;
        Backend backend = backendFor(GL.getCapabilities().OpenGL40,
                GL.getCapabilities().GL_ARB_draw_buffers_blend);
        if (backend == Backend.NONE) {
            return Scope.noop();
        }
        int maximum = GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS);
        List<AttachmentState> states = new ArrayList<>(maximum);
        for (int index = 0; index < maximum; index++) {
            if (!isolateGlass && index != emissionIndex) continue;
            int drawBuffer = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + index);
            if (drawBuffer == GL11.GL_NONE) {
                continue;
            }
            ByteBuffer colorMask = BufferUtils.createByteBuffer(4);
            GL30.glGetBooleani_v(GL11.GL_COLOR_WRITEMASK, index, colorMask);
            states.add(new AttachmentState(
                    index,
                    GL30.glIsEnabledi(GL11.GL_BLEND, index),
                    GL30.glGetIntegeri(GL14.GL_BLEND_SRC_RGB, index),
                    GL30.glGetIntegeri(GL14.GL_BLEND_DST_RGB, index),
                    GL30.glGetIntegeri(GL14.GL_BLEND_SRC_ALPHA, index),
                    GL30.glGetIntegeri(GL14.GL_BLEND_DST_ALPHA, index),
                    GL30.glGetIntegeri(GL20.GL_BLEND_EQUATION_RGB, index),
                    GL30.glGetIntegeri(GL20.GL_BLEND_EQUATION_ALPHA, index),
                    colorMask.get(0) != 0,
                    colorMask.get(1) != 0,
                    colorMask.get(2) != 0,
                    colorMask.get(3) != 0));
        }

        for (AttachmentState state : states) {
            if (!isolateGlass) {
                // GBA encodes emission RGB: alpha is blue, never opacity.
                GL30.glColorMaski(state.index(), true, true, true, true);
                if (transparent) {
                    GL30.glEnablei(GL11.GL_BLEND, state.index());
                    setBlendFunction(backend, state.index(), GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
                    setBlendEquation(backend, state.index(), GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
                } else {
                    GL30.glDisablei(GL11.GL_BLEND, state.index());
                }
            } else if (writesColor(state.index())) {
                BlendFactors factors = factorsFor(state.index());
                GL30.glEnablei(GL11.GL_BLEND, state.index());
                setBlendFunction(backend, state.index(), factors.sourceRgb(), factors.destinationRgb(),
                        factors.sourceAlpha(), factors.destinationAlpha());
                setBlendEquation(backend, state.index(), GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            } else if (state.index() == emissionIndex) {
                // Only the mod-owned emission channels may accumulate; leave encoded pack
                // buffers and the muzzle-light channel behind transparent glass untouched.
                GL30.glColorMaski(state.index(), false, true, true, true);
                GL30.glEnablei(GL11.GL_BLEND, state.index());
                setBlendFunction(backend, state.index(), GL11.GL_ONE, GL11.GL_ONE,
                        GL11.GL_ONE, GL11.GL_ONE);
                setBlendEquation(backend, state.index(), GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            } else {
                GL30.glColorMaski(state.index(), false, false, false, false);
            }
        }
        return new Scope(backend, states, emissionIndex);
    }

    static Backend backendFor(boolean openGL40, boolean arbDrawBuffersBlend) {
        if (openGL40) {
            return Backend.CORE;
        }
        return arbDrawBuffersBlend ? Backend.ARB : Backend.NONE;
    }

    static BlendFactors factorsFor(int drawBufferIndex) {
        return new BlendFactors(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    static boolean writesColor(int drawBufferIndex) {
        return drawBufferIndex == 0;
    }

    private static void setBlendFunction(Backend backend, int index, int sourceRgb, int destinationRgb,
                                         int sourceAlpha, int destinationAlpha) {
        if (backend == Backend.CORE) {
            GL40.glBlendFuncSeparatei(index, sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
        } else {
            ARBDrawBuffersBlend.glBlendFuncSeparateiARB(
                    index, sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
        }
    }

    private static void setBlendEquation(Backend backend, int index, int equationRgb, int equationAlpha) {
        if (backend == Backend.CORE) {
            GL40.glBlendEquationSeparatei(index, equationRgb, equationAlpha);
        } else {
            ARBDrawBuffersBlend.glBlendEquationSeparateiARB(index, equationRgb, equationAlpha);
        }
    }

    enum Backend {
        CORE,
        ARB,
        NONE
    }

    record BlendFactors(int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha) {}

    private record AttachmentState(int index, boolean enabled,
                                   int sourceRgb, int destinationRgb,
                                   int sourceAlpha, int destinationAlpha,
                                   int equationRgb, int equationAlpha,
                                   boolean redMask, boolean greenMask,
                                   boolean blueMask, boolean alphaMask) {}

    static final class Scope implements AutoCloseable {
        private final Backend backend;
        private final List<AttachmentState> states;
        private boolean closed;
        private final int emissionIndex;

        private Scope(Backend backend, List<AttachmentState> states, int emissionIndex) {
            this.emissionIndex = emissionIndex;
            this.backend = backend;
            this.states = states;
        }

        private static Scope noop() {
            return new Scope(Backend.NONE, List.of(), -1);
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (backend == Backend.NONE) {
                return;
            }
            for (AttachmentState state : states) {
                GL30.glColorMaski(state.index(), state.redMask(), state.greenMask(),
                        state.blueMask(), state.alphaMask());
                if (writesColor(state.index()) || state.index() == emissionIndex) {
                    setBlendFunction(backend, state.index(), state.sourceRgb(), state.destinationRgb(),
                            state.sourceAlpha(), state.destinationAlpha());
                    setBlendEquation(backend, state.index(), state.equationRgb(), state.equationAlpha());
                    if (state.enabled()) {
                        GL30.glEnablei(GL11.GL_BLEND, state.index());
                    } else {
                        GL30.glDisablei(GL11.GL_BLEND, state.index());
                    }
                }
            }
        }
    }
}
