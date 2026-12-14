package com.sgr792.gwo.client.handoff;

/** First-person draw clocks must not advance behind an outgoing renderer. */
final class DrawRenderReadinessPolicy {
    private DrawRenderReadinessPolicy() {}

    static boolean canPublish(boolean screenOpen, boolean firstPerson) {
        return !screenOpen && firstPerson;
    }

    static boolean canPublishBeforeRender(boolean cachedMainHandIsGwo,
                                          boolean outgoingGunOwnsRender) {
        return cachedMainHandIsGwo && !outgoingGunOwnsRender;
    }
}
