package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.runtime.RuntimeActionPhase;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Immutable time graph shared by finite weapon actions. It translates one action clock into
 * authored raw states and the normalized enter/loop/exit/action phases used by interruption rules.
 */
public final class RuntimeActionGraph {
    private static final ConcurrentHashMap<String, RuntimeActionGraph> SINGLE_CACHE = new ConcurrentHashMap<>();
    private final List<Node> nodes;

    private RuntimeActionGraph(List<Node> nodes) {
        this.nodes = nodes;
    }

    public static RuntimeActionGraph single(String actionId, String stateName) {
        String state = stateName == null || stateName.isBlank() ? actionId : stateName;
        String action = actionId == null ? "" : actionId;
        return SINGLE_CACHE.computeIfAbsent(action + '\u0000' + state,
                ignored -> new RuntimeActionGraph(List.of(new Node(state, RuntimeActionPhase.ACTION, 0L))));
    }

    public static RuntimeActionGraph of(String actionId, List<TimedState> states) {
        if (states == null || states.isEmpty()) return single(actionId, actionId);
        ArrayList<TimedState> sorted = new ArrayList<>(states);
        sorted.sort(Comparator.comparingLong(TimedState::timeMs));
        ArrayList<Node> nodes = new ArrayList<>(sorted.size());
        for (TimedState state : sorted) {
            if (state == null || state.name() == null || state.name().isBlank()) continue;
            long atMs = Math.max(0L, state.timeMs());
            Node node = new Node(state.name(), state.phase(), atMs);
            if (!nodes.isEmpty() && nodes.getLast().timeMs() == atMs) {
                nodes.set(nodes.size() - 1, node);
            } else {
                nodes.add(node);
            }
        }
        return nodes.isEmpty() ? single(actionId, actionId)
                : new RuntimeActionGraph(List.copyOf(nodes));
    }

    public int indexAt(long elapsedMs) {
        long elapsed = Math.max(0L, elapsedMs);
        int index = 0;
        for (int i = 1; i < nodes.size(); i++) {
            if (elapsed < nodes.get(i).timeMs()) break;
            index = i;
        }
        return index;
    }

    public Node nodeAt(long elapsedMs) {
        return nodes.get(indexAt(elapsedMs));
    }

    public Node node(int index) {
        return nodes.get(Math.clamp(index, 0, nodes.size() - 1));
    }

    public List<Node> nodes() {
        return nodes;
    }

    public record TimedState(String name, RuntimeActionPhase phase, long timeMs) {
        public TimedState(String name, long timeMs) {
            this(name, RuntimeActionPhase.ACTION, timeMs);
        }

        public TimedState {
            phase = phase == null ? RuntimeActionPhase.ACTION : phase;
        }
    }

    public record Node(String state, RuntimeActionPhase phase, long timeMs) {}
}
