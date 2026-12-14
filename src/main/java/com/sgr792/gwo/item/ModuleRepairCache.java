package com.sgr792.gwo.item;

import java.util.WeakHashMap;
import net.minecraft.nbt.ListTag;

/** Per-thread, bounded validation cache. Exact snapshots also detect in-place NBT edits. */
final class ModuleRepairCache {
    private final WeakHashMap<Object, Entry> entries = new WeakHashMap<>();

    boolean matches(Object stack, Object definition, String root, ListTag modules) {
        Entry entry = entries.get(stack);
        return entry != null && entry.definition == definition && entry.root.equals(root)
                && entry.modules.equals(modules);
    }

    void remember(Object stack, Object definition, String root, ListTag modules) {
        if (entries.size() >= 256) entries.clear();
        entries.put(stack, new Entry(definition, root, modules.copy()));
    }

    private record Entry(Object definition, String root, ListTag modules) {}
}
