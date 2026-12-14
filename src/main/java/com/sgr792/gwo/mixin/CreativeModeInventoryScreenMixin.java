package com.sgr792.gwo.mixin;

import com.sgr792.gwo.GwoMod;
import com.sgr792.gwo.client.gui.CreativeInventoryLayout;
import com.sgr792.gwo.client.gui.CreativeInventoryPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only GWO's added controls; native window, tabs, slots and search rendering stay untouched. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin
        extends EffectRenderingInventoryScreen<CreativeModeInventoryScreen.ItemPickerMenu>
        implements CreativeInventoryPanel.Host {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private float scrollOffs;
    @Shadow private EditBox searchBox;
    @Shadow protected abstract void refreshSearchResults();
    @Unique private CreativeInventoryPanel gwo$panel;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }
    @Unique private boolean gwo$isContentTab() { return GwoMod.CONTENT_TAB.isBound() && selectedTab == GwoMod.CONTENT_TAB.get(); }
    @Inject(method = "init", at = @At("TAIL"))
    private void gwo$init(CallbackInfo ci) {
        if (searchBox == null) return;
        gwo$panel = addRenderableWidget(new CreativeInventoryPanel(font, new CreativeInventoryLayout(leftPos, topPos, height), this, gwo$panel));
        gwo$configure();
        if (gwo$isContentTab()) refreshSearchResults();
    }
    @Override @Unique public void gwo$focus(AbstractWidget widget) { searchBox.setFocused(false); setFocused(widget); }
    @Override @Unique public void gwo$applyFilter() { clearDraggingState(); quickCraftSlots.clear(); refreshSearchResults(); }
    @Inject(method = "selectTab", at = @At("TAIL"))
    private void gwo$select(CreativeModeTab tab, CallbackInfo ci) { gwo$configure(); }
    @Unique private void gwo$configure() {
        if (gwo$panel == null) return;
        gwo$panel.setVisible(gwo$isContentTab());
        if (gwo$isContentTab()) { searchBox.setCanLoseFocus(true); searchBox.setFocused(false); }
    }
    @Inject(method = "refreshSearchResults", at = @At("HEAD"), cancellable = true)
    private void gwo$filter(CallbackInfo ci) {
        if (!gwo$isContentTab() || gwo$panel == null) return;
        menu.items.clear(); menu.items.addAll(gwo$panel.filter(selectedTab.getDisplayItems(), searchBox.getValue()));
        scrollOffs = 0; menu.scrollTo(0); ci.cancel();
    }
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void gwo$click(double x, double y, int button, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.mouseClicked(x, y, button)) ci.setReturnValue(true);
    }
    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void gwo$release(double x, double y, int button, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.releaseCaptured()) ci.setReturnValue(true);
    }
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void gwo$drag(double x, double y, int button, double dx, double dy, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.capturesDrag()) ci.setReturnValue(true);
    }
    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void gwo$inside(double x, double y, int left, int top, int button, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.contains(x, y)) ci.setReturnValue(false);
    }
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void gwo$scroll(double x, double y, double dx, double dy, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.mouseScrolled(x, y, dx, dy)) ci.setReturnValue(true);
    }
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void gwo$key(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.keyPressed(key, scan, modifiers)) ci.setReturnValue(true);
    }
    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void gwo$type(char character, int modifiers, CallbackInfoReturnable<Boolean> ci) {
        if (gwo$panel != null && gwo$panel.blocksTyping()) ci.setReturnValue(true);
    }
    @Override protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return (gwo$panel == null || !gwo$panel.isPopupOpen()) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }
    @Inject(method = "renderLabels", at = @At("TAIL"))
    private void gwo$packMenu(GuiGraphics g, int x, int y, CallbackInfo ci) {
        if (gwo$panel != null) gwo$panel.renderPackMenu(g, x, y);
    }
    @Inject(method = "render", at = @At("TAIL"))
    private void gwo$controlTooltip(GuiGraphics g, int x, int y, float tick, CallbackInfo ci) {
        if (gwo$panel != null && menu.getCarried().isEmpty()) gwo$panel.renderControlTooltip(g, x, y);
    }
}
