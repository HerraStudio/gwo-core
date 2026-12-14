package com.sgr792.gwo.client.render.gpu;

import java.util.ArrayDeque;
import java.util.Deque;

final class RenderBatchTracker {
    private RenderBatchKey previous;
    private final Deque<Boolean> sourceScopes = new ArrayDeque<>();

    Decision record(RenderBatchKey candidate) {
        markTrackedDraw();
        BatchRejectReason candidateReason = RenderBatchPolicy.rejectCandidate(candidate);
        if (candidateReason != null) {
            previous = null;
            return new Decision(Outcome.REJECTED, candidateReason);
        }
        if (previous == null) {
            previous = candidate;
            return new Decision(Outcome.START, null);
        }
        BatchRejectReason reason = RenderBatchPolicy.rejectReason(previous, candidate);
        previous = candidate;
        return reason == null
                ? new Decision(Outcome.BATCH_OK, null)
                : new Decision(Outcome.REJECTED, reason);
    }

    void invalidate() {
        previous = null;
    }

    void enterSourceScope() {
        sourceScopes.push(false);
    }

    void exitSourceScope() {
        if (sourceScopes.isEmpty()) {
            invalidate();
            return;
        }
        boolean trackedDraw = sourceScopes.pop();
        if (!trackedDraw) {
            invalidate();
        } else if (!sourceScopes.isEmpty()) {
            sourceScopes.pop();
            sourceScopes.push(true);
        }
    }

    private void markTrackedDraw() {
        if (sourceScopes.isEmpty()) return;
        sourceScopes.pop();
        sourceScopes.push(true);
    }

    enum Outcome {
        START,
        BATCH_OK,
        REJECTED
    }

    record Decision(Outcome outcome, BatchRejectReason rejectReason) {
        boolean reuseMaterialBindings() {
            return outcome == Outcome.BATCH_OK;
        }
    }
}
