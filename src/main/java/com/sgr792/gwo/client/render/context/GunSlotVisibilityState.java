package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.content.GunDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class GunSlotVisibilityState {
    public static final GunSlotVisibilityState EMPTY = new GunSlotVisibilityState(List.of(), List.of());

    private final List<String> showRules;
    private final List<String> hideRules;

    private GunSlotVisibilityState(List<String> showRules, List<String> hideRules) {
        this.showRules = showRules;
        this.hideRules = hideRules;
    }

    public static GunSlotVisibilityState of(GunDefinition.GunBoneVisibility visibility,
                                            Set<String> occupiedSlots) {
        if (visibility == null || !visibility.enabled() || visibility.slotRules().isEmpty()) {
            return EMPTY;
        }
        Set<String> occupied = occupiedSlots == null ? Set.of() : occupiedSlots;
        List<String> show = new ArrayList<>();
        List<String> hide = new ArrayList<>();
        for (var entry : visibility.slotRules().entrySet()) {
            GunDefinition.GunBoneSlotVisibility rule = entry.getValue();
            if (rule == null) continue;
            boolean slotOccupied = occupied.contains(entry.getKey());
            show.addAll(slotOccupied ? rule.occupiedShow() : rule.emptyShow());
            hide.addAll(slotOccupied ? rule.occupiedHide() : rule.emptyHide());
        }
        if (show.isEmpty() && hide.isEmpty()) {
            return EMPTY;
        }
        return new GunSlotVisibilityState(List.copyOf(show), List.copyOf(hide));
    }

    public Boolean visibility(String boneName, GltfModelCache.BakedGltfModel model) {
        if (showRules.isEmpty() && hideRules.isEmpty()) return null;
        if (matchesAny(boneName, showRules, model)) {
            return false;
        }
        if (matchesAny(boneName, hideRules, model)) {
            return true;
        }
        return false;
    }

    public boolean empty() {
        return showRules.isEmpty() && hideRules.isEmpty();
    }

    public static boolean matchesAny(String boneName, List<String> rules, GltfModelCache.BakedGltfModel model) {
        for (String rule : rules) {
            if (boneMatchesRule(boneName, rule, model)) {
                return true;
            }
        }
        return false;
    }

    static boolean boneMatchesRule(String boneName,
                                   String rule,
                                   GltfModelCache.BakedGltfModel model) {
        if (boneName == null || rule == null || rule.isBlank()) return false;
        if (boneName.equals(rule) || (boneName.length() > rule.length()
                && boneName.charAt(rule.length()) == '/' && boneName.startsWith(rule))) return true;
        return model != null && model.hasAncestor(boneName, rule);
    }
}
