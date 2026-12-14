package com.sgr792.gwo.client.render.context;
import com.sgr792.gwo.content.ModuleStateValues;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Immutable content-pack settings used while compiling animated cartridge attachment slots. */
public record AmmoSlotSettings(String markerPrefix,
                               String markerSuffix,
                               String magazineInGunRoot,
                               Set<String> magazineInGunNodes,
                               String magazineInHandRoot,
                               Set<String> magazineInHandNodes,
                               String chamberRoot,
                               Set<String> chamberNodes,
                               FillOrder fillOrder,
                               int expectedSlots, int directChamberVisibleFrame) {
    public static final AmmoSlotSettings DEFAULT = new AmmoSlotSettings(
            "j_ammo_", "", "j_mag1", Set.of(), "j_mag2", Set.of(), "", Set.of(),
            FillOrder.ASCENDING, 0);

    public AmmoSlotSettings(String markerPrefix, String magazineInGunRoot, Set<String> magazineInGunNodes,
                            String magazineInHandRoot, Set<String> magazineInHandNodes, String chamberRoot,
                            Set<String> chamberNodes, FillOrder fillOrder, int expectedSlots) {
        this(markerPrefix, "", magazineInGunRoot, magazineInGunNodes, magazineInHandRoot,
                magazineInHandNodes, chamberRoot, chamberNodes, fillOrder, expectedSlots);
    }

    public AmmoSlotSettings(String markerPrefix, String markerSuffix, String magazineInGunRoot,
                            Set<String> magazineInGunNodes, String magazineInHandRoot, Set<String> magazineInHandNodes,
                            String chamberRoot, Set<String> chamberNodes, FillOrder fillOrder, int expectedSlots) {
        this(markerPrefix, markerSuffix, magazineInGunRoot, magazineInGunNodes, magazineInHandRoot,
                magazineInHandNodes, chamberRoot, chamberNodes, fillOrder, expectedSlots, -1);
    }

    public AmmoSlotSettings {
        markerPrefix = normalized(markerPrefix, "j_ammo_");
        markerSuffix = markerSuffix == null ? "" : markerSuffix.trim();
        magazineInGunRoot = normalized(magazineInGunRoot, "j_mag1");
        magazineInGunNodes = immutableNames(magazineInGunNodes);
        magazineInHandRoot = normalized(magazineInHandRoot, "j_mag2");
        magazineInHandNodes = immutableNames(magazineInHandNodes);
        chamberRoot = chamberRoot == null ? "" : chamberRoot.trim();
        chamberNodes = immutableNames(chamberNodes);
        fillOrder = fillOrder == null ? FillOrder.ASCENDING : fillOrder;
        expectedSlots = Math.max(0, expectedSlots);
    }

    public static AmmoSlotSettings fromStates(Map<String, String> states) {
        if (states == null || states.isEmpty()) return DEFAULT;
        return new AmmoSlotSettings(
                states.getOrDefault("ammo_slot_marker_prefix", DEFAULT.markerPrefix()),
                states.getOrDefault("ammo_slot_marker_suffix", ""),
                states.getOrDefault("ammo_slot_magazine_in_gun_root", DEFAULT.magazineInGunRoot()),
                csv(states.get("ammo_slot_magazine_in_gun_nodes")),
                states.getOrDefault("ammo_slot_magazine_in_hand_root", DEFAULT.magazineInHandRoot()),
                csv(states.get("ammo_slot_magazine_in_hand_nodes")),
                states.getOrDefault("ammo_slot_chamber_root", ""),
                csv(states.get("ammo_slot_chamber_nodes")),
                FillOrder.parse(states.get("ammo_slot_fill_order")),
                integer(states.get("ammo_slot_expected_slots")),
                ModuleStateValues.integer(states.get("ammo_slot_direct_chamber_visible_frame"),
                        "direct_chamber_visible_frame", -1, -1));
    }

    public boolean explicitlyScopesChamber() {
        return !chamberRoot.isBlank() || !chamberNodes.isEmpty();
    }

    /** Narrow read for per-bone visibility; shares constructor defaults without parsing slot lists. */
    public static String magazineInHandRootFromStates(Map<String, String> states) {
        return states == null ? DEFAULT.magazineInHandRoot()
                : normalized(states.get("ammo_slot_magazine_in_hand_root"), DEFAULT.magazineInHandRoot());
    }

    private static String normalized(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static Set<String> immutableNames(Iterable<String> names) {
        if (names == null) return Set.of();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String name : names) {
            if (name != null && !name.isBlank()) result.add(name.trim());
        }
        return Set.copyOf(result);
    }

    private static Set<String> csv(String value) {
        if (value == null || value.isBlank()) return Set.of();
        List<String> names = new ArrayList<>();
        for (String entry : value.split(",")) names.add(entry);
        return immutableNames(names);
    }

    private static int integer(String value) {
        return Math.max(0, ModuleStateValues.integer(value, "ammo_slots", 0));
    }

    public enum FillOrder {
        ASCENDING,
        DESCENDING;

        static FillOrder parse(String value) {
            if (value == null || value.isBlank()) return ASCENDING;
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return ASCENDING;
            }
        }
    }
}
