package com.sgr792.gwo.client.render.context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** Render-object-owned scratch data. A new render context invalidates all dynamic decisions. */
final class MagazineVisibilityFrameCache {
    private Object frame;
    private int used;
    private final ArrayList<Entry> entries = new ArrayList<>();

    boolean shouldHide(Object frame, Map<String, String> states, Object model, String bone,
                       boolean firstPerson, String logical, String clip, Function<String, String> parent) {
        if (states == null || !states.containsKey(MagazineInHandVisibility.VISIBLE_ACTIONS_KEY)
                || bone == null || bone.isBlank()) return false;
        if (this.frame != frame) {
            this.frame = frame;
            for (int i = 0; i < used; i++) entries.get(i).clear();
            used = 0;
        }
        Entry entry = null;
        for (int i = 0; i < used; i++) {
            Entry candidate = entries.get(i);
            if (candidate.states == states && candidate.model == model) { entry = candidate; break; }
        }
        if (entry == null) {
            // Unusual packs cannot grow retained scratch storage without bound.
            if (used == 64) return MagazineInHandVisibility.shouldHide(states, bone, firstPerson, logical, clip, parent);
            if (used == entries.size()) entries.add(new Entry());
            entry = entries.get(used++);
            entry.states = states;
            entry.model = model;
            entry.root = MagazineInHandVisibility.magazineRoot(states);
        }
        Boolean belongs = entry.subtree.get(bone);
        if (belongs == null) {
            belongs = MagazineInHandVisibility.inSubtree(bone, entry.root, parent);
            entry.subtree.put(bone, belongs);
        }
        if (!belongs) return false;
        if (entry.visible == null || entry.firstPerson != firstPerson
                || !Objects.equals(entry.logical, logical) || !Objects.equals(entry.clip, clip)) {
            entry.visible = MagazineInHandVisibility.visibleForConfiguredAction(states, firstPerson, logical, clip);
            entry.firstPerson = firstPerson;
            entry.logical = logical;
            entry.clip = clip;
        }
        return !entry.visible;
    }

    private static final class Entry {
        Map<String, String> states;
        Object model;
        String root, logical, clip;
        boolean firstPerson;
        Boolean visible;
        final HashMap<String, Boolean> subtree = new HashMap<>();

        void clear() {
            states = null;
            model = null;
            root = logical = clip = null;
            visible = null;
            subtree.clear();
        }
    }
}
