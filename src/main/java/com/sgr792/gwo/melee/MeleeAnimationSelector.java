package com.sgr792.gwo.melee;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chooses a stable first-person melee variant from the states actually declared by the gun. */
public final class MeleeAnimationSelector {
    private static final Pattern VARIANT_NAME = Pattern.compile(
            "^melee_(miss|hit|fatal)_([0-9]+)$", Pattern.CASE_INSENSITIVE);

    private MeleeAnimationSelector() {
    }

    public static String select(boolean hasTarget, boolean predictedFatal, long actionSequence,
                                Collection<String> availableStates) {
        return select(hasTarget, predictedFatal, actionSequence, "", availableStates);
    }

    public static String select(boolean hasTarget, boolean predictedFatal, long actionSequence,
                                String weaponIdentity, Collection<String> availableStates) {
        List<String> misses = variants(availableStates, "miss");
        List<String> hits = variants(availableStates, "hit");
        List<String> fatals = variants(availableStates, "fatal");
        if (!hasTarget) return choose(misses, actionSequence, weaponIdentity, "miss", "melee_miss_01");
        if (predictedFatal && !fatals.isEmpty()) {
            return choose(fatals, actionSequence, weaponIdentity, "fatal", "melee_fatal_01");
        }
        return choose(hits, actionSequence, weaponIdentity, "hit", "melee_hit_01");
    }

    static List<String> variants(Collection<String> availableStates, String category) {
        if (availableStates == null || category == null) return List.of();
        ArrayList<Variant> matches = new ArrayList<>();
        for (String state : availableStates) {
            if (state == null) continue;
            Matcher matcher = VARIANT_NAME.matcher(state);
            if (!matcher.matches() || !category.equalsIgnoreCase(matcher.group(1))) continue;
            try {
                matches.add(new Variant(state, Integer.parseInt(matcher.group(2))));
            } catch (NumberFormatException ignored) {
                // Unreasonably large numeric suffixes are not valid selectable variants.
            }
        }
        matches.sort(Comparator.comparingInt(Variant::number).thenComparing(Variant::state));
        return matches.stream().map(Variant::state).toList();
    }

    private static String choose(List<String> variants, long actionSequence, String weaponIdentity,
                                 String category, String fallback) {
        if (variants == null || variants.isEmpty()) return fallback;
        if (variants.size() == 1) return variants.getFirst();

        ArrayList<String> ordered = new ArrayList<>(variants);
        if (weaponIdentity != null && !weaponIdentity.isBlank()) {
            shuffle(ordered, seed(weaponIdentity, category));
        }
        int index = Math.floorMod(actionSequence - 1L, ordered.size());
        return ordered.get(index);
    }

    /**
     * Builds a stable per-weapon permutation. Consecutive melee requests walk that
     * shuffled order, so every declared variant is used and adjacent attacks cannot
     * repeat while clients that know the same request id resolve the same clip.
     */
    private static void shuffle(ArrayList<String> variants, long seed) {
        long state = seed;
        for (int index = variants.size() - 1; index > 0; index--) {
            state = mix64(state + 0x9e3779b97f4a7c15L);
            int swapIndex = (int) Math.floorMod(state, index + 1L);
            Collections.swap(variants, index, swapIndex);
        }
    }

    private static long seed(String weaponIdentity, String category) {
        long hash = 0xcbf29ce484222325L;
        for (int index = 0; index < weaponIdentity.length(); index++) {
            hash ^= weaponIdentity.charAt(index);
            hash *= 0x100000001b3L;
        }
        if (category != null) {
            for (int index = 0; index < category.length(); index++) {
                hash ^= category.charAt(index);
                hash *= 0x100000001b3L;
            }
        }
        return mix64(hash);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    private record Variant(String state, int number) {
    }
}
