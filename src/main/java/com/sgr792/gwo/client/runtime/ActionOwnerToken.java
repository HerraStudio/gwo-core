package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;

/** One token owns state, animation layers, timed callbacks and presentation side effects. */
public record ActionOwnerToken(ActionCatalog action, long generation, int hand, String id) {
    public ActionOwnerToken {
        if (action == null) throw new IllegalArgumentException("Action owner requires an action");
        generation = Math.max(1L, generation);
        hand = Math.max(0, hand);
        id = id == null || id.isBlank() ? ownerId(action, generation, hand) : id;
    }

    public static ActionOwnerToken create(String actionId, long generation) {
        return create(actionId, generation, 0);
    }

    public static ActionOwnerToken create(String actionId, long generation, int hand) {
        ActionCatalog action = ActionCatalog.require(actionId);
        return new ActionOwnerToken(action, generation, hand, ownerId(action, generation, hand));
    }

    private static String ownerId(ActionCatalog action, long generation, int hand) {
        return action.id() + "#" + generation + (hand == 0 ? "" : "@hand" + hand);
    }
}
