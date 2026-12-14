package com.sgr792.gwo.client.render.gpu;

public enum BatchRejectReason {
    NULL("null"),
    SOURCE("source"),
    SHADOW("shadow"),
    PASS("pass"),
    SHADER("shader"),
    MATERIAL("material"),
    BUFFER("buffer"),
    TRANSPARENT("transparent"),
    UBO("ubo");

    private final String debugName;

    BatchRejectReason(String debugName) {
        this.debugName = debugName;
    }

    public String debugName() {
        return debugName;
    }
}
