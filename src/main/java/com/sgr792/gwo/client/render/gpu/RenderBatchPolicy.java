package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.render.GwoRenderPass;

final class RenderBatchPolicy {
    private RenderBatchPolicy() {
    }

    static boolean canBatch(RenderBatchKey previous, RenderBatchKey next) {
        return rejectReason(previous, next) == null;
    }

    static BatchRejectReason rejectCandidate(RenderBatchKey candidate) {
        if (candidate == null) return BatchRejectReason.NULL;
        if (forbiddenPass(candidate.pass())) return BatchRejectReason.PASS;
        if (forbiddenSource(candidate.sourceClass())) return BatchRejectReason.SOURCE;
        if (candidate.shadow()) return BatchRejectReason.SHADOW;
        return null;
    }

    static BatchRejectReason rejectReason(RenderBatchKey previous, RenderBatchKey next) {
        BatchRejectReason previousReason = rejectCandidate(previous);
        if (previousReason != null) return previousReason;
        BatchRejectReason nextReason = rejectCandidate(next);
        if (nextReason != null) return nextReason;
        if (previous.pass() != next.pass()
                || previous.renderTypeKey() != next.renderTypeKey()) return BatchRejectReason.PASS;
        if (previous.shaderId() != next.shaderId()) return BatchRejectReason.SHADER;
        if (previous.transparent() != next.transparent()) return BatchRejectReason.TRANSPARENT;
        if (!previous.material().equals(next.material())) return BatchRejectReason.MATERIAL;
        if (previous.bufferKey() != next.bufferKey() || !previous.drawState().equals(next.drawState())) {
            return BatchRejectReason.BUFFER;
        }
        if (previous.sourceClass() != next.sourceClass() || !previous.source().equals(next.source())) {
            return BatchRejectReason.SOURCE;
        }
        if (previous.uboKey() != next.uboKey() || previous.uboGeneration() != next.uboGeneration()) {
            return BatchRejectReason.UBO;
        }
        return null;
    }

    private static boolean forbiddenPass(GwoRenderPass pass) {
        return pass == GwoRenderPass.GUI_ITEM || pass == GwoRenderPass.MODIFY_SCREEN;
    }

    private static boolean forbiddenSource(RenderBatchKey.SourceClass sourceClass) {
        return sourceClass == RenderBatchKey.SourceClass.FX
                || sourceClass == RenderBatchKey.SourceClass.GUI
                || sourceClass == RenderBatchKey.SourceClass.UNKNOWN;
    }
}
