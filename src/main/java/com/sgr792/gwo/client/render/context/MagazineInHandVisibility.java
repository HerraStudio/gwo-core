package com.sgr792.gwo.client.render.context;

import java.util.Map;
import java.util.function.Function;

/** Content-controlled visibility for the temporary magazine copy used by reload animations. */
public final class MagazineInHandVisibility {
    public static final String VISIBLE_ACTIONS_KEY = "magazine_in_hand_visible_actions";

    private MagazineInHandVisibility() {}

    /**
     * Returns whether this bone belongs to a configured in-hand magazine subtree that must be hidden.
     * Packs without the visibility key retain their existing authored-animation behaviour.
     */
    public static boolean shouldHide(Map<String, String> states, String boneName,
                                     boolean firstPerson, String logicalState, String clipName,
                                     Function<String, String> parent) {
        if (states == null || !states.containsKey(VISIBLE_ACTIONS_KEY)
                || boneName == null || boneName.isBlank()) {
            return false;
        }
        String root = magazineRoot(states);
        // Most attachment bones are not part of the temporary magazine. Do not parse the
        // action whitelist/override mappings for those bones on every firing frame.
        return inSubtree(boneName, root, parent)
                && !visibleForConfiguredAction(states, firstPerson, logicalState, clipName);
    }

    /** Root cartridge markers have no magazine mesh subtree, so their scope is checked by the caller. */
    public static boolean visibleForConfiguredAction(Map<String, String> states, boolean firstPerson,
                                                     String logicalState, String clipName) {
        if (states == null || !states.containsKey(VISIBLE_ACTIONS_KEY)) return true;
        String visibleActions = states.get(VISIBLE_ACTIONS_KEY);
        return firstPerson && (matchesAction(visibleActions, logicalState)
                || matchesAction(visibleActions, clipName)
                || matchesAnimationOverride(states, visibleActions, logicalState)
                || matchesAnimationOverride(states, visibleActions, clipName));
    }

    /**
     * A module may replace a semantic action such as {@code reload} with a content-specific clip
     * such as {@code reload_xmaglrg}. Runtime hand-off can expose that replacement as either the
     * logical state or the clip name, so visibility must follow the authored override mapping
     * instead of requiring content packs to duplicate every replacement in the whitelist.
     */
    private static boolean matchesAnimationOverride(Map<String, String> states,
                                                    String configuredActions,
                                                    String action) {
        if (configuredActions == null || configuredActions.isBlank()
                || action == null || action.isBlank()) return false;
        int tokenStart = 0;
        for (int index = 0; index <= configuredActions.length(); index++) {
            boolean separator = index == configuredActions.length()
                    || configuredActions.charAt(index) == ','
                    || configuredActions.charAt(index) == ';'
                    || Character.isWhitespace(configuredActions.charAt(index));
            if (!separator) continue;
            if (index > tokenStart) {
                String semanticAction = configuredActions.substring(tokenStart, index);
                String override = states.get("animation_override." + semanticAction);
                if (override != null && override.equalsIgnoreCase(action.trim())) return true;
            }
            tokenStart = index + 1;
        }
        return false;
    }

    static boolean matchesAction(String configured, String action) {
        if (configured == null || configured.isBlank() || action == null || action.isBlank()) return false;
        int actionStart = 0;
        int actionEnd = action.length();
        while (actionStart < actionEnd && Character.isWhitespace(action.charAt(actionStart))) actionStart++;
        while (actionEnd > actionStart && Character.isWhitespace(action.charAt(actionEnd - 1))) actionEnd--;
        int tokenStart = 0;
        for (int index = 0; index <= configured.length(); index++) {
            boolean separator = index == configured.length()
                    || configured.charAt(index) == ','
                    || configured.charAt(index) == ';'
                    || Character.isWhitespace(configured.charAt(index));
            if (!separator) continue;
            if (index > tokenStart && index - tokenStart == actionEnd - actionStart
                    && configured.regionMatches(true, tokenStart, action, actionStart, actionEnd - actionStart)) {
                return true;
            }
            tokenStart = index + 1;
        }
        return false;
    }

    static String magazineRoot(Map<String, String> states) {
        return com.sgr792.gwo.client.runtime.RenderPreparationOptions.magazineRoot()
                ? AmmoSlotSettings.magazineInHandRootFromStates(states)
                : AmmoSlotSettings.fromStates(states).magazineInHandRoot();
    }

    static boolean inSubtree(String boneName, String root, Function<String, String> parent) {
        if (root == null || root.isBlank()) return false;
        String current = boneName;
        for (int guard = 0; guard < 256 && current != null && !current.isBlank(); guard++) {
            if (root.equals(current) || (current.length() > root.length() && current.charAt(root.length()) == '/' && current.startsWith(root))) return true;
            if (parent == null) return false;
            String next = parent.apply(current);
            if (current.equals(next)) return false;
            current = next;
        }
        return false;
    }
}
