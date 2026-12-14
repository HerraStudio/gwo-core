package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.ActionCatalog;

import java.util.Set;

/**
 * Action priority and interruption rules shared by all weapons.
 * Content-authored interrupt rules are narrow overrides (for example a per-round reload window),
 * not copies of this table.
 */
public final class RuntimeActionArbitrationMatrix {
    private static final Set<String> FINITE = java.util.Arrays.stream(ActionCatalog.values())
            .filter(ActionCatalog::finite).map(ActionCatalog::id)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final Set<String> CONTINUOUS = java.util.Arrays.stream(ActionCatalog.values())
            .filter(action -> !action.finite()).map(ActionCatalog::id)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private RuntimeActionArbitrationMatrix() {
    }

    public static AnimationInterruptPolicy.Resolution resolve(String active, String incoming) {
        String from = normalize(active);
        String to = normalize(incoming);
        if (!FINITE.contains(from) || !(FINITE.contains(to) || CONTINUOUS.contains(to))) {
            return AnimationInterruptPolicy.Resolution.DEFAULT;
        }

        ActionCatalog fromAction = ActionCatalog.require(from);
        ActionCatalog toAction = ActionCatalog.require(to);
        ActionCatalog.Family incomingFamily = toAction.family();
        boolean aim = toAction == ActionCatalog.AIM;
        boolean sprint = toAction == ActionCatalog.SPRINT;

        return switch (fromAction.family()) {
            case INSPECT -> incomingFamily == ActionCatalog.Family.FIRE
                    || incomingFamily == ActionCatalog.Family.RELOAD
                    || incomingFamily == ActionCatalog.Family.MELEE
                    || incomingFamily == ActionCatalog.Family.EQUIP
                    || sprint ? interrupt(0.04F) : reject();
            case MODE -> incomingFamily == ActionCatalog.Family.FIRE
                    || incomingFamily == ActionCatalog.Family.RELOAD
                    || incomingFamily == ActionCatalog.Family.MELEE
                    || incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.03F)
                    : aim ? allow() : sprint ? interrupt(0.04F) : reject();
            case FIRE -> incomingFamily == ActionCatalog.Family.FIRE
                    || incomingFamily == ActionCatalog.Family.RELOAD
                    || incomingFamily == ActionCatalog.Family.MELEE
                    || incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.03F)
                    : incomingFamily == ActionCatalog.Family.RECHAMBER || sprint ? interrupt(0.04F)
                    : aim ? allow() : reject();
            case RELOAD -> incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.04F)
                    : aim ? allow() : reject();
            case RECHAMBER -> incomingFamily == ActionCatalog.Family.FIRE ? queue(0.02F)
                    : incomingFamily == ActionCatalog.Family.MELEE
                    || incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.04F)
                    : aim ? allow() : reject();
            case MELEE -> incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.04F)
                    : incomingFamily == ActionCatalog.Family.MELEE ? queue(0.035F) : reject();
            case CHARGE -> incomingFamily == ActionCatalog.Family.FIRE ? interrupt(0.02F)
                    : incomingFamily == ActionCatalog.Family.EQUIP
                    || incomingFamily == ActionCatalog.Family.MELEE ? interrupt(0.04F)
                    : aim ? allow() : reject();
            case EQUIP -> incomingFamily == ActionCatalog.Family.EQUIP ? interrupt(0.04F)
                    : toAction.finite() ? queue(0.04F) : reject();
            case POSE -> reject();
        };
    }

    public static Set<String> finiteActions() {
        return FINITE;
    }

    public static Set<String> continuousActions() {
        return CONTINUOUS;
    }

    private static AnimationInterruptPolicy.Resolution allow() {
        return resolution(AnimationInterruptPolicy.Decision.ALLOW, 0.0F);
    }

    private static AnimationInterruptPolicy.Resolution interrupt(float transition) {
        return resolution(AnimationInterruptPolicy.Decision.INTERRUPT, transition);
    }

    private static AnimationInterruptPolicy.Resolution reject() {
        return resolution(AnimationInterruptPolicy.Decision.REJECT, 0.0F);
    }

    private static AnimationInterruptPolicy.Resolution queue(float transition) {
        return resolution(AnimationInterruptPolicy.Decision.QUEUE, transition);
    }

    private static AnimationInterruptPolicy.Resolution resolution(AnimationInterruptPolicy.Decision decision,
                                                                   float transition) {
        return new AnimationInterruptPolicy.Resolution(decision, transition, 0);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
