package com.sgr792.gwo.client;

final class GunRenderHandoffPolicy {
    private GunRenderHandoffPolicy() {
    }

    static boolean shouldSuppressStaleOutgoingGwo(boolean actualMainHandIsGwo,
                                                  boolean renderedStackIsGwo) {
        return !actualMainHandIsGwo && renderedStackIsGwo;
    }

    static boolean shouldUseActualGwoStack(boolean actualMainHandIsGwo,
                                           boolean renderedStackIsGwo,
                                           boolean sameGunIdentity,
                                           boolean outgoingGunOwnsRender) {
        return actualMainHandIsGwo
                && renderedStackIsGwo
                && !sameGunIdentity
                && !outgoingGunOwnsRender;
    }

    static boolean shouldSuppressCachedEmptyHand(boolean actualMainHandIsGwo,
                                                  boolean renderedStackIsEmpty) {
        return actualMainHandIsGwo && renderedStackIsEmpty;
    }
}
