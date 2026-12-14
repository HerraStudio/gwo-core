package com.sgr792.gwo.client.runtime;

public record RuntimeBaseSample(String clipName, float timeSeconds, boolean empty, float partialTick,
                                double clockSeconds) {
    public RuntimeBaseSample(String clipName, float timeSeconds, boolean empty, float partialTick) {
        this(clipName, timeSeconds, empty, partialTick, (double) timeSeconds);
    }

    public RuntimeBaseSample(String clipName, double clockSeconds, boolean empty, float partialTick) {
        this(clipName, (float) clockSeconds, empty, partialTick, clockSeconds);
    }
    public RuntimeBaseSample(String clipName, float timeSeconds) {
        this(clipName, timeSeconds, false, 1.0F);
    }

    public RuntimeBaseSample(String clipName, float timeSeconds, boolean empty) {
        this(clipName, timeSeconds, empty, 1.0F);
    }
}
