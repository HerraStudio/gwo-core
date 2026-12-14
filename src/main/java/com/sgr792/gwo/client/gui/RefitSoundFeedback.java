package com.sgr792.gwo.client.gui;

/** Screen-local edge detection and acknowledgement ownership, independent of rendering. */
final class RefitSoundFeedback {
    private boolean opened;
    private boolean closed;
    private String hovered = "";
    private long moduleRequest;
    private RefitSoundEvent moduleEvent;
    private long ammoRequest;

    RefitSoundEvent open() {
        if (opened || closed) return null;
        opened = true;
        return RefitSoundEvent.OPEN;
    }

    RefitSoundEvent close() {
        if (closed) return null;
        closed = true;
        moduleEvent = null;
        ammoRequest = 0;
        return RefitSoundEvent.BACK;
    }

    RefitSoundEvent hover(String token) {
        if (closed || hovered.equals(token)) return null;
        hovered = token;
        return token.isEmpty() ? null : RefitSoundEvent.HOVER;
    }

    void submitModules(long request, RefitSoundEvent event) {
        moduleRequest = request;
        moduleEvent = event;
    }

    RefitSoundEvent completeModules(long request, boolean success) {
        if (closed || request != moduleRequest) return null;
        RefitSoundEvent event = moduleEvent;
        moduleEvent = null;
        return success ? event : null;
    }

    void submitAmmo(long request) {
        ammoRequest = request;
    }

    RefitSoundEvent completeAmmo(long request, boolean success) {
        if (closed || ammoRequest == 0 || request != ammoRequest) return null;
        ammoRequest = 0;
        return success ? RefitSoundEvent.AMMO : null;
    }
}
