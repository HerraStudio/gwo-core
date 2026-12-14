package com.sgr792.gwo.animation.lua;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import org.luaj.vm2.*;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.*;
import org.luaj.vm2.lib.jse.JseMathLib;

/** Content-only Lua VM. No JVM objects, IO, native modules or filesystem searchers are exposed. */
public final class LuaAnimationProgram {
    public static final List<String> CONFIG_KEYS = List.of("animation_machine", "animation_controller",
            "pose_graph", "animation_events", "paired_aim_actions", "animation_clips", "animation_commands");
    private final String path;
    private final Globals globals = new Globals();
    private final Budget budget = new Budget();
    private final Map<String, LuaValue> modules = new HashMap<>();
    private final Set<String> loading = new HashSet<>();
    private final Map<String, String> sources = new LinkedHashMap<>();
    private final Function<String, String> reader;
    private final LuaValue machine;

    public LuaAnimationProgram(String path, Function<String, String> reader) {
        this.path = path;
        this.reader = reader;
        globals.load(new BaseLib());
        globals.load(new PackageLib());
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new JseMathLib());
        globals.load(budget);
        LuaC.install(globals);
        for (String name : List.of("dofile", "loadfile", "load", "collectgarbage", "print",
                "package", "debug", "io", "os", "luajava", "coroutine", "pcall", "xpcall")) {
            globals.set(name, LuaValue.NIL);
        }
        globals.set("require", new OneArgFunction() {
            @Override public LuaValue call(LuaValue name) { return module(scriptPath(name.checkjstring())); }
        });
        globals.set("array", new OneArgFunction() {
            @Override public LuaValue call(LuaValue value) {
                LuaTable meta = new LuaTable(); meta.set("__gwo_array", LuaValue.TRUE);
                value.checktable().setmetatable(meta); return value;
            }
        });
        budget.reset();
        try { machine = module(path); }
        catch (RuntimeException error) { throw new IllegalArgumentException("Cannot load Lua animation " + path + ": " + error.getMessage(), error); }
        if (!machine.istable()) throw new IllegalArgumentException(path + " must return a state-machine table");
        for (String hook : List.of("select", "plan", "interrupt", "phase", "sample")) {
            if (!machine.get(hook).isfunction()) throw new IllegalArgumentException(path + " missing hook: " + hook);
        }
    }

    public static String scriptPath(String id) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || id.contains(".."))
            throw new IllegalArgumentException("Invalid Lua script id: " + id);
        String[] parts = id.split(":", 2);
        return "assets/" + parts[0] + "/scripts/" + parts[1] + ".lua";
    }

    private LuaValue module(String name) {
        if (modules.containsKey(name)) return modules.get(name);
        if (sources.size() >= 64 || !loading.add(name)) throw new IllegalArgumentException("Cyclic/oversized Lua imports: " + name);
        try {
            String source = reader.apply(name);
            if (source == null || source.length() > 1_000_000) throw new IllegalArgumentException("Missing/oversized Lua source: " + name);
            sources.put(name, source);
            LuaValue result = globals.load(source, "@" + name).call();
            modules.put(name, result);
            return result;
        } finally { loading.remove(name); }
    }

    public synchronized JsonObject config() {
        return toJson(machine.get("config"), 0).getAsJsonObject();
    }

    public JsonObject sources() {
        JsonObject result = new JsonObject(); sources.forEach(result::addProperty); return result;
    }

    public synchronized LuaValue call(String hook, LuaValue... args) {
        budget.reset();
        try { return machine.get(hook).invoke(LuaValue.varargsOf(args)).arg1(); }
        catch (RuntimeException exception) {
            throw new IllegalArgumentException("Lua animation " + path + " [" + hook + "]: " + exception.getMessage(), exception);
        }
    }

    /** Optional hooks do not change the contract of existing content scripts. */
    public synchronized boolean hasHook(String hook) {
        return machine.get(hook).isfunction();
    }

    public static LuaTable values(Map<String, String> values) {
        LuaTable result = new LuaTable(0, values.size());
        values.forEach((key, value) -> result.set(key, value == null ? "" : value));
        return result;
    }

    public static LuaValue fromJson(JsonElement value) {
        if (value == null || value.isJsonNull()) return LuaValue.NIL;
        if (value.isJsonObject()) {
            LuaTable result = new LuaTable();
            value.getAsJsonObject().entrySet().forEach(e -> result.set(e.getKey(), fromJson(e.getValue())));
            return result;
        }
        if (value.isJsonArray()) {
            LuaTable result = new LuaTable(); int i = 1;
            for (JsonElement item : value.getAsJsonArray()) result.set(i++, fromJson(item));
            return result;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return LuaValue.valueOf(primitive.getAsBoolean());
        if (primitive.isNumber()) return LuaValue.valueOf(primitive.getAsDouble());
        return LuaValue.valueOf(primitive.getAsString());
    }

    private static JsonElement toJson(LuaValue value, int depth) {
        if (depth > 48) throw new IllegalArgumentException("Lua configuration is cyclic or too deeply nested");
        if (value.isnil()) return JsonNull.INSTANCE;
        if (value.isboolean()) return new JsonPrimitive(value.toboolean());
        if (value.type() == LuaValue.TNUMBER) {
            double n = value.todouble();
            if (!Double.isFinite(n)) throw new IllegalArgumentException("Non-finite Lua configuration value");
            return new JsonPrimitive(n);
        }
        if (value.type() == LuaValue.TSTRING) return new JsonPrimitive(value.tojstring());
        LuaTable table = value.checktable();
        boolean array = table.length() > 0 || table.getmetatable() != null
                && table.getmetatable().get("__gwo_array").toboolean();
        if (array) {
            JsonArray result = new JsonArray();
            if (table.length() > 10000) throw new IllegalArgumentException("Oversized Lua array");
            for (int i = 1; i <= table.length(); i++) result.add(toJson(table.get(i), depth + 1));
            return result;
        }
        JsonObject result = new JsonObject();
        for (LuaValue key : table.keys()) result.add(key.checkjstring(), toJson(table.get(key), depth + 1));
        return result;
    }

    private static final class Budget extends DebugLib {
        private int remaining;
        void reset() { remaining = 1_000_000; }
        @Override public void onInstruction(int pc, Varargs v, int top) {
            if (--remaining < 0) throw new IllegalArgumentException("Lua animation instruction budget exceeded");
        }
    }
}
