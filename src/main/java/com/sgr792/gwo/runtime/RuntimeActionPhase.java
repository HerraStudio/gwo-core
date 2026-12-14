package com.sgr792.gwo.runtime;

/** Explicit ENTER / LOOP / EXIT / ACTION phase shared by content, client tasks and server validation. */
public enum RuntimeActionPhase {
    ENTER("enter"),
    LOOP("loop"),
    EXIT("exit"),
    ACTION("action");

    private final String id;

    RuntimeActionPhase(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static RuntimeActionPhase parse(String value) {
        if (value == null || value.isBlank()) return ACTION;
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "enter" -> ENTER;
            case "loop" -> LOOP;
            case "exit" -> EXIT;
            case "action" -> ACTION;
            default -> throw new IllegalArgumentException("Unknown runtime action phase '" + value + "'");
        };
    }
}

