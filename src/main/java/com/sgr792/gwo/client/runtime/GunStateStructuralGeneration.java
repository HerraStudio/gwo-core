package com.sgr792.gwo.client.runtime;

/** Client-local, lifecycle-owned structural observer; it never mutates server/NBT revisions. */
public final class GunStateStructuralGeneration {
    private Object owner;
    private Object content;
    private boolean observed;
    private long generation;

    public long observe(Object owner, Object content) {
        if (!observed || this.owner != owner || !java.util.Objects.equals(this.content, content)) {
            this.owner = owner;
            this.content = content;
            observed = true;
            generation++;
        }
        return generation;
    }

    public long generation() {
        return generation;
    }

    public void clear() {
        owner = null;
        content = null;
        observed = false;
    }
}
