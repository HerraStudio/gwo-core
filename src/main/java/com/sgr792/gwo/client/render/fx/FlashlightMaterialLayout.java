package com.sgr792.gwo.client.render.fx;

/** Only locally inspected shader layouts; attachment zero is unlit RGB at AFTER_ENTITIES. */
final class FlashlightMaterialLayout {
    private FlashlightMaterialLayout() {}
    static boolean supported(String name) {
        if(name==null) return false;
        return switch(name.toLowerCase(java.util.Locale.ROOT)) {
            case "iterationt 2.0.0 normalfix.zip", "iterationt 3.2.0.zip", "iterationt 3.2.0 gwo normalfix.zip" -> true;
            default -> false;
        };
    }
}
