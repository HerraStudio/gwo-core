package com.sgr792.gwo.client.render.command;

import com.sgr792.gwo.client.render.context.PoseFrameView;

import java.util.function.Consumer;

public final class RenderCommand implements AutoCloseable {
    private final RenderCommandPass pass;
    private final String source;
    private final Runnable action;
    private final PoseFrameView.Lease leaseSource;
    private final Consumer<PoseFrameView.Lease> leasedAction;
    private final boolean leaseRequired;
    private PoseFrameView.Lease ownedLease;

    public RenderCommand(RenderCommandPass pass, String source, Runnable action) {
        this(pass, source, action, null, null, false, null);
    }

    private RenderCommand(RenderCommandPass pass, String source, Runnable action,
                          PoseFrameView.Lease leaseSource,
                          Consumer<PoseFrameView.Lease> leasedAction,
                          boolean leaseRequired,
                          PoseFrameView.Lease ownedLease) {
        this.pass = pass == null ? RenderCommandPass.OPAQUE : pass;
        this.source = source == null || source.isBlank() ? "unknown" : source;
        this.action = action == null ? () -> {} : action;
        this.leaseSource = leaseSource;
        this.leasedAction = leasedAction;
        this.leaseRequired = leaseRequired;
        this.ownedLease = ownedLease;
    }

    public static RenderCommand of(RenderCommandPass pass, String source) {
        return of(pass, source, () -> {});
    }

    public static RenderCommand of(RenderCommandPass pass, String source, Runnable action) {
        return new RenderCommand(pass, source, action);
    }

    public static RenderCommand of(RenderCommandPass pass, String source,
                                   PoseFrameView.Lease lease,
                                   Consumer<PoseFrameView.Lease> action) {
        Consumer<PoseFrameView.Lease> safeAction = action == null ? ignored -> {} : action;
        if (lease == null) return of(pass, source, () -> safeAction.accept(null));
        return new RenderCommand(pass, source, () -> {}, lease,
                safeAction, true, null);
    }

    RenderCommand accept() {
        if (!leaseRequired) {
            return new RenderCommand(pass, source, action, null, leasedAction, false, null);
        }
        PoseFrameView.Lease sourceLease = leaseSource != null ? leaseSource : ownedLease;
        if (sourceLease == null) throw new IllegalStateException("Leased render command is closed");
        PoseFrameView.Lease retained = sourceLease.retain();
        return new RenderCommand(pass, source, action, null, leasedAction, true, retained);
    }

    public RenderCommandPass pass() { return pass; }
    public String source() { return source; }
    public Runnable action() { return action; }

    public void execute() {
        if (leasedAction != null) {
            PoseFrameView.Lease lease = ownedLease;
            if (lease == null) throw new IllegalStateException("Leased render command was not accepted");
            leasedAction.accept(lease);
            return;
        }
        action.run();
    }

    @Override
    public void close() {
        PoseFrameView.Lease lease = ownedLease;
        if (lease == null) return;
        ownedLease = null;
        lease.close();
    }
}
