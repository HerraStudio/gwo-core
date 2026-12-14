package com.sgr792.gwo.client.thirdperson;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;

/** Render-call-scoped owner identity captured before the item renderer loses its entity argument. */
public final class ThirdPersonRenderOwner {
    private static final ThreadLocal<Deque<Owner>> OWNERS = ThreadLocal.withInitial(ArrayDeque::new);

    private ThirdPersonRenderOwner() { }

    public static Scope push(UUID ownerId) {
        OWNERS.get().push(new Owner(ownerId, null));
        return new Scope();
    }

    public static Scope pushEntity(LivingEntity owner) {
        OWNERS.get().push(new Owner(owner == null ? null : owner.getUUID(), owner));
        return new Scope();
    }

    public static UUID current() {
        Owner owner = OWNERS.get().peek();
        return owner == null ? null : owner.id();
    }

    public static LivingEntity currentEntity() {
        Owner owner = OWNERS.get().peek();
        return owner == null ? null : owner.entity();
    }

    public static final class Scope implements AutoCloseable {
        private boolean closed;
        private Scope() { }
        @Override public void close() {
            if (closed) return;
            closed = true;
            Deque<Owner> owners = OWNERS.get();
            owners.pop();
            if (owners.isEmpty()) OWNERS.remove();
        }
    }

    private record Owner(UUID id, LivingEntity entity) { }
}
