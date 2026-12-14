package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.runtime.RuntimeActionPhase;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

/** Compiles one content-authored action sequence into an immutable runtime timeline. */
public final class AnimationMachinePlanner {
    private AnimationMachinePlanner() {
    }

    public static Plan plan(String actionId, String selectedState, GunDefinition definition,
                            AnimationStateSelector.Context context,
                            ToLongFunction<String> durationResolver) {
        String safeState = selectedState == null || selectedState.isBlank() ? actionId : selectedState;
        ToLongFunction<String> durations = durationResolver == null ? ignored -> 1L : durationResolver;
        if (definition != null && definition.animationMachine().script() != null) {
            var result = definition.animationMachine().script().call("plan",
                    org.luaj.vm2.LuaValue.valueOf(actionId), org.luaj.vm2.LuaValue.valueOf(safeState),
                    com.sgr792.gwo.animation.lua.LuaAnimationProgram.values(context == null
                            ? Map.of("selected_state", safeState) : withSelectedState(context.values(safeState), safeState)),
                    new org.luaj.vm2.lib.OneArgFunction() {
                        @Override public org.luaj.vm2.LuaValue call(org.luaj.vm2.LuaValue state) {
                            return org.luaj.vm2.LuaValue.valueOf(Math.max(1L, durations.applyAsLong(state.checkjstring())));
                        }
                    });
            List<Step> steps = new ArrayList<>();
            var scriptSteps = result.get("steps").checktable();
            if (scriptSteps.length() > 128) throw new IllegalArgumentException("Lua animation has too many steps");
            for (int i = 1; i <= scriptSteps.length(); i++) {
                var s = scriptSteps.get(i);
                String state = s.get("state").checkjstring();
                if (state.isBlank()) throw new IllegalArgumentException("Lua animation step state cannot be blank");
                steps.add(new Step(state, s.get("marker").optjstring("action"),
                        RuntimeActionPhase.parse(s.get("phase").optjstring("action")),
                        scriptTime(s.get("time_ms"), false), scriptTime(s.get("duration_ms"), true)));
            }
            List<Event> events = new ArrayList<>();
            var scriptEvents = result.get("events").checktable();
            if (scriptEvents.length() > 128) throw new IllegalArgumentException("Lua animation has too many events");
            for (int i = 1; i <= scriptEvents.length(); i++) {
                var e = scriptEvents.get(i);
                events.add(new Event(e.get("type").checkjstring(), scriptTime(e.get("time_ms"), false)));
            }
            long duration = scriptTime(result.get("duration_ms"), true);
            long previous = -1;
            for (Step step : steps) {
                if (step.timeMs() < previous || step.timeMs() + step.durationMs() > duration)
                    throw new IllegalArgumentException("Lua animation steps must be ordered and fit the timeline");
                previous = step.timeMs();
            }
            previous = -1;
            for (Event event : events) {
                if (event.timeMs() < previous || event.timeMs() >= duration)
                    throw new IllegalArgumentException("Lua animation events must be ordered and fit the timeline");
                previous = event.timeMs();
            }
            return new Plan(duration, steps, events);
        }
        GunDefinition.AnimationMachineAction action = definition == null
                ? null : definition.animationMachine().action(actionId);
        Map<String, String> values = context == null
                ? Map.of("selected_state", safeState)
                : withSelectedState(context.values(safeState), safeState);
        GunDefinition.AnimationMachineSequence sequence = selectSequence(action, values);
        List<GunDefinition.AnimationMachineStep> authoredSteps = sequence == null
                ? List.of(new GunDefinition.AnimationMachineStep(safeState, "shot"))
                : sequence.steps();

        List<Step> steps = new ArrayList<>(authoredSteps.size());
        Map<String, Long> markers = new LinkedHashMap<>();
        long cursor = 0L;
        for (GunDefinition.AnimationMachineStep authored : authoredSteps) {
            long duration = Math.max(1L, durations.applyAsLong(authored.state()));
            steps.add(new Step(authored.state(), authored.marker(),
                    RuntimeActionPhase.parse(authored.phase()), cursor, duration));
            markers.putIfAbsent(authored.marker(), cursor);
            markers.putIfAbsent(authored.state(), cursor);
            cursor += duration;
        }
        if (!authoredSteps.isEmpty()) {
            cursor += followUpDuration(authoredSteps.getLast().state(), definition, durations);
        }
        markers.putIfAbsent("action", 0L);
        markers.putIfAbsent("shot", 0L);

        List<Event> events = new ArrayList<>();
        if (action != null) {
            for (GunDefinition.AnimationMachineEvent event : action.events()) {
                if (!AnimationStateSelector.matches(event.conditions(), values)) continue;
                Long markerTime = markers.get(event.marker());
                if (markerTime == null) {
                    throw new IllegalArgumentException("animation_machine action " + actionId
                            + " event references missing marker: " + event.marker());
                }
                events.add(new Event(event.type(), markerTime + event.offsetMs()));
            }
        }
        events.sort(Comparator.comparingLong(Event::timeMs));
        long eventEnd = events.stream().mapToLong(Event::timeMs).max().orElse(-1L) + 1L;
        return new Plan(Math.max(Math.max(1L, cursor), eventEnd), List.copyOf(steps), List.copyOf(events));
    }

    private static long scriptTime(org.luaj.vm2.LuaValue value, boolean positive) {
        double time = value.checkdouble();
        if (!Double.isFinite(time) || time != Math.rint(time) || time < (positive ? 1 : 0)
                || time > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid Lua animation time_ms: " + time);
        return (long) time;
    }

    /**
     * A channel's {@code next_state} is appended to the same owned animation sequence by
     * {@link GunAnimationHandler}. It therefore belongs to the finite action's lifetime even
     * though it is not a second machine step (and must not dispatch presentation events again).
     */
    private static long followUpDuration(String lastState, GunDefinition definition,
                                         ToLongFunction<String> durations) {
        if (definition == null || lastState == null || lastState.isBlank()) return 0L;
        Set<String> visited = new HashSet<>();
        visited.add(lastState);
        long duration = 0L;
        String state = lastState;
        while (true) {
            GunDefinition.AnimationChannel channel = definition.animationController().channel(state);
            if (channel == null || channel.nextState() == null || channel.nextState().isBlank()) break;
            String next = channel.nextState();
            if (!visited.add(next)) break;
            GunDefinition.AnimationChannel nextChannel = definition.animationController().channel(next);
            if (nextChannel == null || nextChannel.loop()) break;
            long nextDuration = Math.max(1L, durations.applyAsLong(next));
            duration = Long.MAX_VALUE - duration < nextDuration ? Long.MAX_VALUE : duration + nextDuration;
            state = next;
        }
        return duration;
    }

    private static GunDefinition.AnimationMachineSequence selectSequence(
            GunDefinition.AnimationMachineAction action, Map<String, String> values) {
        if (action == null || action.sequences().isEmpty()) return null;
        List<IndexedSequence> sequences = new ArrayList<>(action.sequences().size());
        for (int index = 0; index < action.sequences().size(); index++) {
            sequences.add(new IndexedSequence(index, action.sequences().get(index)));
        }
        sequences.sort(Comparator
                .comparingInt((IndexedSequence value) -> value.sequence().priority()).reversed()
                .thenComparing(Comparator.comparingInt(
                        (IndexedSequence value) -> value.sequence().conditions().size()).reversed())
                .thenComparingInt(IndexedSequence::index));
        for (IndexedSequence candidate : sequences) {
            if (AnimationStateSelector.matches(candidate.sequence().conditions(), values)) {
                return candidate.sequence();
            }
        }
        return null;
    }

    private static Map<String, String> withSelectedState(Map<String, String> values, String selectedState) {
        HashMap<String, String> result = new HashMap<>(values);
        result.put("selected_state", selectedState);
        return Map.copyOf(result);
    }

    /** The trigger gate has already played the prefix. Shift all shot events with the animation. */
    public static Plan fromShot(Plan plan) {
        long offset = plan.steps().stream().filter(s -> "shot".equals(s.marker()))
                .mapToLong(Step::timeMs).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Gated fire sequence needs a shot marker"));
        return new Plan(plan.durationMs() - offset,
                plan.steps().stream().filter(s -> s.timeMs() >= offset)
                        .map(s -> new Step(s.state(), s.marker(), s.phase(), s.timeMs() - offset, s.durationMs())).toList(),
                plan.events().stream().filter(e -> e.timeMs() >= offset)
                        .map(e -> new Event(e.type(), e.timeMs() - offset)).toList());
    }

    public record Plan(long durationMs, List<Step> steps, List<Event> events) {
        public Plan {
            durationMs = Math.max(1L, durationMs);
            steps = steps == null ? List.of() : List.copyOf(steps);
            events = events == null ? List.of() : List.copyOf(events);
        }
    }

    public record Step(String state, String marker, RuntimeActionPhase phase,
                       long timeMs, long durationMs) {
    }

    public record Event(String type, long timeMs) {
    }

    private record IndexedSequence(int index, GunDefinition.AnimationMachineSequence sequence) {
    }
}
