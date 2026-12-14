package com.sgr792.gwo.client.gui;

final class RefitHoverPreviewDelay {
    enum Decision { KEEP, WAIT, APPLY }

    private final long delayMs;
    private String activeToken = "working";
    private String pendingToken = "";
    private long pendingSinceMs;

    RefitHoverPreviewDelay(long delayMs) {
        this.delayMs = Math.max(0L, delayMs);
    }

    Decision request(String requestedToken, long nowMs) {
        String token = requestedToken == null || requestedToken.isBlank() ? "working" : requestedToken;
        if ("working".equals(token)) {
            this.pendingToken = "";
            if ("working".equals(this.activeToken)) return Decision.KEEP;
            this.activeToken = "working";
            return Decision.APPLY;
        }
        if (token.equals(this.activeToken)) {
            this.pendingToken = "";
            return Decision.KEEP;
        }
        if (!token.equals(this.pendingToken)) {
            this.pendingToken = token;
            this.pendingSinceMs = nowMs;
            return this.delayMs == 0L ? activatePending() : Decision.WAIT;
        }
        if (nowMs - this.pendingSinceMs < this.delayMs) return Decision.WAIT;
        return activatePending();
    }

    void reset() {
        this.activeToken = "working";
        this.pendingToken = "";
        this.pendingSinceMs = 0L;
    }

    private Decision activatePending() {
        this.activeToken = this.pendingToken;
        this.pendingToken = "";
        return Decision.APPLY;
    }
}
