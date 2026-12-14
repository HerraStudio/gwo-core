package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.animation.lua.LuaAnimationProgram;
import com.sgr792.gwo.content.GunDefinition;
import java.util.HashMap;
import java.util.Map;
import org.luaj.vm2.LuaValue;

/** Presentation-only memory owned by one held weapon, never by the shared Lua VM. */
public final class RuntimeAnimationMemory {
    private String identity = "";
    private GunDefinition definition;
    private long generation;
    private long revision;
    private Map<String, String> values = Map.of();

    public void accept(GunDefinition current, RuntimeGunTaskHandler.LifecycleSnapshot event) {
        if (current == null || event == null || event.identityId().isBlank()) return;
        LuaAnimationProgram script = current.animationMachine().script();
        if (script == null || !script.hasHook("on_action")) return;
        if (event.generation() < generation) return;
        if (!sameDefinition(current) || !identity.equals(event.identityId())) {
            if (event.status() != RuntimeGunTaskHandler.LifecycleStatus.STARTED) return;
            clear();
            definition = current;
            identity = event.identityId();
        }
        generation = event.generation();
        Map<String, String> context = new HashMap<>(values);
        context.put("progress", Float.toString(event.progress() / 1000.0F));
        context.put("phase", event.phase());
        LuaValue result = script.call("on_action",
                LuaValue.valueOf(event.status().name().toLowerCase(java.util.Locale.ROOT)),
                LuaValue.valueOf(event.actionId()), LuaValue.valueOf(event.state()),
                LuaAnimationProgram.values(context));
        if (result.isnil()) return;
        var keys = result.checktable().keys();
        if (keys.length > 32) throw new IllegalArgumentException("Too many animation memory values");
        Map<String, String> next = new HashMap<>(values);
        for (LuaValue key : keys) {
            String name = key.checkjstring();
            if (!name.matches("memory\\.[a-z0-9_]{1,48}"))
                throw new IllegalArgumentException("Animation memory key must start with memory.: " + name);
            LuaValue value = result.get(key);
            if (value.type() != LuaValue.TSTRING || value.checkjstring().length() > 128)
                throw new IllegalArgumentException("Animation memory values must be strings up to 128 characters");
            next.put(name, value.checkjstring());
        }
        if (next.size() > 32) throw new IllegalArgumentException("Too many animation memory values");
        if (!values.equals(next)) revision++;
        values = Map.copyOf(next);
    }

    public Map<String, String> values(String itemIdentity, GunDefinition current) {
        return sameDefinition(current) && identity.equals(itemIdentity) ? values : Map.of();
    }

    private boolean sameDefinition(GunDefinition current) {
        return definition != null && current != null && java.util.Objects.equals(definition.gltfModel(), current.gltfModel())
                && definition.animationMachine().script() == current.animationMachine().script();
    }

    public void clear() {
        revision++;
        identity = "";
        definition = null;
        generation = 0;
        values = Map.of();
    }

    public long revision() { return revision; }

    /** Pure selection, also used by snapshot construction; it must not mutate instance state. */
    public static String pose(GunDefinition definition, String kind, String fallback,
                              Map<String, String> context) {
        if (definition == null) return fallback;
        var script = definition.animationMachine().script();
        if (script == null || !script.hasHook("pose")) return fallback;
        String state = script.call("pose", LuaValue.valueOf(kind), LuaValue.valueOf(fallback),
                LuaAnimationProgram.values(context == null ? Map.of() : context)).checkjstring();
        if (definition.animationController().channel(state) == null
                && !definition.animationClips().containsKey(state))
            throw new IllegalArgumentException("Lua pose references unknown state: " + state);
        return state;
    }
}
