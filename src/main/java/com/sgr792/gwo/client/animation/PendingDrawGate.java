package com.sgr792.gwo.client.animation;
final class PendingDrawGate {
    static boolean ready(boolean waiting, long pendingGeneration, long currentGeneration) {
        return waiting && pendingGeneration == currentGeneration;
    }
}
