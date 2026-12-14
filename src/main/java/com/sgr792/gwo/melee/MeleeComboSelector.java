package com.sgr792.gwo.melee;

import com.sgr792.gwo.content.GunDefinition;
import java.util.LinkedHashMap;

/** Selects authored melee attacks without coupling the sequence to unrelated network requests. */
public final class MeleeComboSelector {
    private static final int MAX_CURSORS = 256;
    private static final LinkedHashMap<String, Cursor> CURSORS = new LinkedHashMap<>();

    private MeleeComboSelector() {
    }

    public static synchronized GunDefinition.MeleeAttack next(
            String identityId, String actionId, GunDefinition.MeleeCombo combo, long nowMs) {
        Selection selection = select(identityId, actionId, combo, nowMs, true);
        if (selection == null) return null;
        commit(identityId, actionId, selection);
        return selection.attack();
    }

    /** Selection is provisional: queued/rejected input must not consume a combo step. */
    public static synchronized Selection select(String identityId, String actionId,
            GunDefinition.MeleeCombo combo, long nowMs, boolean previousAttackActive) {
        if (combo == null || combo.attacks().isEmpty()) return null;
        String key = safe(identityId) + '\u0000' + safe(actionId);
        Cursor previous = CURSORS.get(key);
        boolean expired = previous == null || (combo.resetOnFinish()
                ? !previousAttackActive : nowMs - previous.lastUseMs() > combo.resetMs());
        int index;
        if ("random".equals(combo.mode())) {
            long seed = mix(safe(identityId).hashCode(), safe(actionId).hashCode(), nowMs);
            index = Math.floorMod((int) seed, combo.attacks().size());
            if (!expired && combo.attacks().size() > 1 && index == previous.index()) {
                index = (index + 1) % combo.attacks().size();
            }
        } else {
            index = expired ? 0 : (previous.index() + 1) % combo.attacks().size();
        }
        return new Selection(combo.attacks().get(index), index, nowMs);
    }

    public static synchronized void commit(String identityId, String actionId, Selection selection) {
        if (selection == null) return;
        CURSORS.putLast(safe(identityId) + '\u0000' + safe(actionId),
                new Cursor(selection.index(), selection.selectedMs()));
        if (CURSORS.size() > MAX_CURSORS) CURSORS.pollFirstEntry();
    }

    public static synchronized void reset(String identityId) {
        String prefix = safe(identityId) + '\u0000';
        CURSORS.keySet().removeIf(key -> key.startsWith(prefix));
    }

    public static synchronized void clear() {
        CURSORS.clear();
    }

    private static long mix(long a, long b, long c) {
        long value = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c;
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        return value ^ value >>> 33;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private record Cursor(int index, long lastUseMs) {
    }

    public record Selection(GunDefinition.MeleeAttack attack, int index, long selectedMs) {}

    /** Keeps a key press's provisional selection stable until its request is accepted or dropped. */
    public static final class Input {
        private Selection selected;
        private boolean selectionMade;

        public Selection select(String identityId, String actionId, GunDefinition.MeleeCombo combo,
                                long nowMs, boolean previousAttackActive) {
            if (combo == null || !combo.resetOnFinish()) {
                return MeleeComboSelector.select(identityId, actionId, combo, nowMs, previousAttackActive);
            }
            if (!selectionMade) {
                selected = MeleeComboSelector.select(identityId, actionId, combo, nowMs, previousAttackActive);
                selectionMade = true;
            }
            return selected;
        }

        /** An unavailable selection stays rejected for this input. */
        public boolean discarded() {
            return selectionMade && selected == null;
        }
    }
}
