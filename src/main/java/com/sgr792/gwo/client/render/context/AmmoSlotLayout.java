package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.runtime.PerRoundActionController;
import com.sgr792.gwo.client.runtime.ReloadMagazineVisual;
import com.sgr792.gwo.item.GunData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Pre-scanned, numerically ordered cartridge attachment markers for one magazine model. */
public final class AmmoSlotLayout {
    public static final AmmoSlotLayout EMPTY = new AmmoSlotLayout(List.of(), -1);

    private final List<Slot> slots;
    private final int directChamberVisibleFrame;
    private final Map<Scope, List<Slot>> byScope;

    private volatile Occupancy lastOccupancy;

    private record Occupancy(int rounds, boolean chamber, ReloadMagazineVisual replacement, List<Slot> slots) {}

    private AmmoSlotLayout(List<Slot> slots, int directChamberVisibleFrame) {
        this.slots = List.copyOf(slots);
        this.directChamberVisibleFrame = directChamberVisibleFrame;
        EnumMap<Scope, List<Slot>> grouped = new EnumMap<>(Scope.class);
        for (Scope scope : Scope.values()) grouped.put(scope, new ArrayList<>());
        for (Slot slot : slots) grouped.get(slot.scope()).add(slot);
        grouped.replaceAll((scope, values) -> List.copyOf(values));
        this.byScope = Collections.unmodifiableMap(grouped);
    }

    public static AmmoSlotLayout scan(GltfModelCache.BakedGltfModel model, AmmoSlotSettings settings) {
        return scan(model, settings, ignored -> -1);
    }

    static AmmoSlotLayout scan(GltfModelCache.BakedGltfModel model, AmmoSlotSettings settings,
                               ToIntFunction<String> boneIndex) {
        if (model == null) return EMPTY;
        return scan(model.nodeNames(), name -> {
            GltfModelCache.NodeInfo info = model.nodeInfo(name);
            return info == null ? null : info.parent();
        }, boneIndex, settings);
    }

    static AmmoSlotLayout scan(Iterable<String> nodeNames,
                               Function<String, String> parent,
                               ToIntFunction<String> boneIndex,
                               AmmoSlotSettings settings) {
        if (nodeNames == null) return EMPTY;
        AmmoSlotSettings resolved = settings == null ? AmmoSlotSettings.DEFAULT : settings;
        List<Slot> result = new ArrayList<>();
        for (String name : nodeNames) {
            int ordinal = ordinal(name, resolved.markerPrefix(), resolved.markerSuffix());
            if (ordinal < 0) continue;
            java.util.Set<String> ancestors = new java.util.HashSet<>();
            String current = name;
            for (int guard = 0; guard < 256 && current != null && !current.isBlank()
                    && ancestors.add(current); guard++) current = parent == null ? null : parent.apply(current);
            result.add(new Slot(name, ordinal, boneIndex.applyAsInt(name), scope(name, parent, resolved),
                    java.util.Set.copyOf(ancestors)));
        }
        Comparator<Slot> comparator = Comparator.comparingInt(Slot::ordinal).thenComparing(Slot::nodeName);
        if (resolved.fillOrder() == AmmoSlotSettings.FillOrder.DESCENDING) comparator = comparator.reversed();
        result.sort(comparator);
        return result.isEmpty() ? EMPTY : new AmmoSlotLayout(result, resolved.directChamberVisibleFrame());
    }

    public List<Slot> slots() {
        return slots;
    }

    public List<Slot> slots(Scope scope) {
        return scope == null ? List.of() : byScope.getOrDefault(scope, List.of());
    }

    public int size(Scope scope) {
        return slots(scope).size();
    }

    public boolean empty() {
        return slots.isEmpty();
    }

    public boolean supportsExpectedSlots(Scope scope, AmmoSlotSettings settings) {
        int expected = settings == null ? 0 : settings.expectedSlots();
        return expected <= 0 || size(scope) >= expected;
    }

    /**
     * Returns the authored markers that should contain a complete cartridge for the current
     * visual ammo count. The hand-held reload magazine remains populated; its authored
     * animation controls when it enters or leaves the shot instead of the live gun count.
     */
    public List<Slot> visibleSlots(int ammo) {
        return visibleSlots(ammo, ammo > 0);
    }

    /**
     * Resolves cartridge occupancy without assuming that the first round is already chambered.
     * Tube-fed weapons can hold rounds in the magazine while their chamber is still empty.
     */
    public List<Slot> visibleSlots(int ammo, boolean chamberLoaded) {
        return visibleSlots(ammo, chamberLoaded,
                ReloadMagazineVisual.NONE);
    }

    public List<Slot> visibleSlots(GunRenderContext context, int ammo) {
        var replacement = ReloadMagazineVisual.resolve(context.stack(), context.firstPerson());
        var perRound = context.definition() == null ? null : context.definition().perRoundReload();
        if (directChamberVisibleFrame >= 0 && context.firstPerson()
                && PerRoundActionController.INSTANCE.showsIncomingChamberRound(
                        context.stack(), context.definition(), directChamberVisibleFrame)) {
            return visibleSlots(Math.max(1, ammo), true, replacement);
        }
        boolean chambered = ammo > 0 && (perRound == null || !perRound.enabled() || GunData.chamberLoaded(context.stack()));
        return visibleSlots(ammo, chambered, replacement);
    }

    public List<Slot> visibleSlots(int ammo, boolean chamberLoaded,
                                  ReloadMagazineVisual replacement) {
        if (slots.isEmpty()) return List.of();
        int rounds = Math.max(0, ammo);
        boolean occupiedChamber = chamberLoaded && rounds > 0;
        Occupancy previous = lastOccupancy;
        if (previous != null && previous.rounds() == rounds && previous.chamber() == occupiedChamber
                && previous.replacement().equals(replacement)) return previous.slots();

        int magazineRounds = Math.max(0, rounds - (occupiedChamber ? 1 : 0));
        int magazineIndex = 0;
        List<Slot> visible = new ArrayList<>();
        int replacementIndex = 0;
        for (Slot slot : slots) {
            boolean occupied = switch (slot.scope()) {
                case MAGAZINE_IN_GUN -> ++magazineIndex <= magazineRounds;
                case MAGAZINE_IN_HAND -> true;
                case CHAMBER -> occupiedChamber;
                // Explicitly unscoped markers are ignored. Rendering a cartridge at an
                // arbitrary helper bone is much worse than requiring the pack to classify it.
                case OTHER -> false;
            };
            if (!replacement.root().isBlank() && slot.scope() != Scope.CHAMBER
                    && slot.ancestors().contains(replacement.root())) {
                occupied = ++replacementIndex <= replacement.rounds();
            }
            if (occupied) visible.add(slot);
        }
        List<Slot> result = List.copyOf(visible);
        lastOccupancy = new Occupancy(rounds, occupiedChamber, replacement, result);
        return result;
    }

    private static int ordinal(String name, String prefix, String markerSuffix) {
        if (name == null || !name.startsWith(prefix) || !name.endsWith(markerSuffix)
                || name.length() <= prefix.length() + markerSuffix.length()) return -1;
        String suffix = name.substring(prefix.length(), name.length() - markerSuffix.length());
        for (int i = 0; i < suffix.length(); i++) {
            if (!Character.isDigit(suffix.charAt(i))) return -1;
        }
        try {
            return Integer.parseInt(suffix);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static Scope scope(String name, Function<String, String> parent, AmmoSlotSettings settings) {
        if (settings.magazineInGunNodes().contains(name)) return Scope.MAGAZINE_IN_GUN;
        if (settings.magazineInHandNodes().contains(name)) return Scope.MAGAZINE_IN_HAND;
        // An explicit marker assignment takes precedence over an inherited magazine root.
        if (settings.chamberNodes().contains(name)) return Scope.CHAMBER;
        if (descendantOf(name, settings.magazineInGunRoot(), parent)) return Scope.MAGAZINE_IN_GUN;
        if (descendantOf(name, settings.magazineInHandRoot(), parent)) return Scope.MAGAZINE_IN_HAND;
        if (!settings.chamberRoot().isBlank() && descendantOf(name, settings.chamberRoot(), parent)) {
            return Scope.CHAMBER;
        }
        // Existing content uses any j_ammo_* outside j_mag1/j_mag2 as its chamber marker.
        return settings.explicitlyScopesChamber() ? Scope.OTHER : Scope.CHAMBER;
    }

    private static boolean descendantOf(String name, String root, Function<String, String> parent) {
        if (name == null || root == null || root.isBlank() || parent == null) return false;
        String current = name;
        for (int guard = 0; guard < 256 && current != null && !current.isBlank(); guard++) {
            if (root.equals(current)) return true;
            String next = parent.apply(current);
            if (current.equals(next)) return false;
            current = next;
        }
        return false;
    }

    public enum Scope {
        MAGAZINE_IN_GUN,
        MAGAZINE_IN_HAND,
        CHAMBER,
        OTHER
    }

    public record Slot(String nodeName, int ordinal, int boneIndex, Scope scope,
                       java.util.Set<String> ancestors) {
        public Slot(String nodeName, int ordinal, int boneIndex, Scope scope) {
            this(nodeName, ordinal, boneIndex, scope, java.util.Set.of());
        }
    }
}
