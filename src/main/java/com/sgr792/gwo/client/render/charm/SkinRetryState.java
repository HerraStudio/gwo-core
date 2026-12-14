package com.sgr792.gwo.client.render.charm;

/** One in-flight request, with bounded retry backoff after transient failures. */
final class SkinRetryState {
    private boolean loading;
    private boolean complete;
    private int failures;
    private long retryAt;

    synchronized boolean begin(long now) {
        if (loading || complete || now < retryAt) return false;
        loading = true;
        return true;
    }

    synchronized void succeeded() { loading = false; complete = true; }

    synchronized void failed(long now) {
        loading = false;
        long delay = Math.min(300_000L, 5_000L << Math.min(failures++, 6));
        retryAt = now + delay;
    }
}
