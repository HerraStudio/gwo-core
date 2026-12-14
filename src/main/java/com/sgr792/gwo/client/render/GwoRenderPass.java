package com.sgr792.gwo.client.render;

public enum GwoRenderPass {
    FIRST_PERSON(true, true),
    WORLD_ITEM(true, false),
    WORLD_BLOCK_ENTITY(true, false),
    GUI_ITEM(false, false),
    MODIFY_SCREEN(false, false);

    private final boolean shaderPackShaderAllowed;
    private final boolean irisExtendedTargetsAllowed;

    GwoRenderPass(boolean shaderPackShaderAllowed, boolean irisExtendedTargetsAllowed) {
        this.shaderPackShaderAllowed = shaderPackShaderAllowed;
        this.irisExtendedTargetsAllowed = irisExtendedTargetsAllowed;
    }

    public boolean shaderPackShaderAllowed() {
        return shaderPackShaderAllowed;
    }

    public boolean irisExtendedTargetsAllowed() {
        return irisExtendedTargetsAllowed;
    }
}
