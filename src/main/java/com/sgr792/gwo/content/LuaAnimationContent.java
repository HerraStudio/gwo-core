package com.sgr792.gwo.content;

import com.google.gson.JsonObject;
import com.sgr792.gwo.animation.lua.LuaAnimationProgram;
import java.util.function.Function;

/** Resolves pack-local scripts before normal data validation; scripts cannot write gameplay fields. */
public final class LuaAnimationContent {
    private LuaAnimationContent() {}

    public static void expand(JsonObject json, Function<String, String> reader) {
        if (!json.has("state_machine")) return;
        var program = new LuaAnimationProgram(LuaAnimationProgram.scriptPath(json.get("state_machine").getAsString()), reader);
        JsonObject config = program.config();
        for (String key : config.keySet()) {
            if (!LuaAnimationProgram.CONFIG_KEYS.contains(key)) throw new IllegalArgumentException("Lua animation cannot define " + key);
            if (json.has(key)) throw new IllegalArgumentException("Duplicate Java/JSON and Lua animation authority: " + key);
            json.add(key, config.get(key));
        }
        json.add("_lua_sources", program.sources());
    }

    static LuaAnimationProgram program(JsonObject json) {
        if (!json.has("state_machine")) return null;
        if (!json.has("_lua_sources")) throw new IllegalArgumentException("state_machine must be resolved by the content-pack loader");
        JsonObject sources = json.getAsJsonObject("_lua_sources");
        return new LuaAnimationProgram(LuaAnimationProgram.scriptPath(json.get("state_machine").getAsString()),
                name -> sources.has(name) ? sources.get(name).getAsString() : null);
    }
}
