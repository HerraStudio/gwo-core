package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.entity.target.DummySettings;
import com.sgr792.gwo.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class DummySettingsScreen extends Screen {
    private static final Component HEALTH = Component.translatable("screen.gwo.training_dummy.health");
    private final int entityId;
    private String healthText;
    private Button done;

    public DummySettingsScreen(int entityId, float health) {
        super(Component.translatable("entity.gwo.training_dummy"));
        this.entityId = entityId;
        healthText = number(health);
    }

    private static String number(float n) {
        return n == (int)n ? Integer.toString((int)n) : Float.toString(n);
    }

    @Override protected void init() {
        int left = width / 2 - 100;
        int top = height / 2 - 24;
        EditBox health = addRenderableWidget(new EditBox(font, left, top + 14, 200, 20, HEALTH));
        health.setMaxLength(12);
        health.setValue(healthText);
        done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> submit())
                .bounds(left, top + 44, 98, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + 102, top + 44, 98, 20).build());
        health.setResponder(value -> { healthText = value; done.active = parsed().valid(); });
        done.active = parsed().valid();
        setInitialFocus(health);
    }

    private DummySettings parsed() {
        try {
            return new DummySettings(Float.parseFloat(healthText.trim()));
        } catch (NumberFormatException invalid) {
            return new DummySettings(0);
        }
    }

    private void submit() {
        var settings = parsed();
        if (!settings.valid()) return;
        PacketDistributor.sendToServer(new ModPayloads.EditDummySettingsPayload(entityId, settings.maxHealth()));
        onClose();
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (getFocused() instanceof EditBox) { submit(); return true; }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        int top = height / 2 - 24;
        graphics.drawCenteredString(font, title, width / 2, top - 22, 0xffffff);
        graphics.drawString(font, HEALTH, width / 2 - 100, top, 0xffffff);
    }

    @Override public boolean isPauseScreen() { return false; }
}
