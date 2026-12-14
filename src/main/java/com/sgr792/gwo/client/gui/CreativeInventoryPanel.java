package com.sgr792.gwo.client.gui;

import com.sgr792.gwo.client.gui.CreativeInventoryLayout.Rect;
import com.sgr792.gwo.content.CreativeInventoryCatalog;
import com.sgr792.gwo.content.CreativeInventoryCatalog.Category;
import com.sgr792.gwo.content.CreativeInventoryCatalog.Selection;
import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** GWO-only additions around the unchanged native creative menu. */
public final class CreativeInventoryPanel extends AbstractWidget {
    public interface Host {
        void gwo$focus(AbstractWidget widget);
        void gwo$applyFilter();
    }
    private static final int PAPER = 0xffc6c6c6, DARK = 0xff171717, SHADOW = 0xff555555;
    private static final int TEXT = 0xff303030, SECONDARY = 0xff565656, SELECTED = 0xffededed;
    // The layout uses half-GUI-unit coordinates; 18 layout units are the native 9 px font.
    private static final int TEXT_SIZE = 18;
    private static final Map<Category, String> PREFERRED_ITEMS = Map.of(
            Category.ALL, "gwo:gunsmith_workbench", Category.GUNS, "gwo:m4",
            Category.MELEE, "gwo:karambit", Category.ATTACHMENTS, "gwo:slimline_pro_tall",
            Category.AMMO, "gwo:5_56x45", Category.COSMETICS, "gwo:dragon_egg",
            Category.OTHER, "gwo:training_target");
    private static final List<String> GUN_CHILDREN = withAll(CreativeInventoryCatalog.GUN_TYPES);
    private static final List<String> PART_CHILDREN = withAll(CreativeInventoryCatalog.PART_TYPES);
    private final Font font;
    private final Host host;
    private final CreativeInventoryLayout layout;
    private final List<Choice> categories = new ArrayList<>(), packs = new ArrayList<>();
    private final Map<Category, ItemStack> categoryItems = new EnumMap<>(Category.class);
    private Category category = Category.ALL, expanded;
    private String subtype = "", pack = "";
    private Collection<ItemStack> source;
    private CreativeInventoryCatalog catalog;
    private boolean popup, capturedClick;
    private int cursor, packCursor, packOffset, childOffset, packPopupWidth = 210;
    private Rect childBounds;

    public CreativeInventoryPanel(Font font, CreativeInventoryLayout layout, Host host, CreativeInventoryPanel previous) {
        super(layout.x(0), layout.y(36), layout.size(484), layout.screenHeight - layout.y(36), Component.translatable("creative.gwo.categories"));
        this.font = font; this.layout = layout; this.host = host;
        if (previous != null) {
            category = previous.category; subtype = previous.subtype; pack = previous.pack; expanded = previous.expanded; childOffset = previous.childOffset;
        }
        rebuildCategories(); visible = false;
    }
    public CreativeInventoryLayout layout() { return layout; }
    public boolean isPopupOpen() { return popup; }
    public void setVisible(boolean value) { visible = value; if (!value) { popup = false; capturedClick = false; } }
    public List<ItemStack> filter(Collection<ItemStack> stacks, String query) {
        if (catalog == null || stacks != source) {
            source = stacks; catalog = CreativeInventoryCatalog.from(stacks);
            rebuildCategoryItems();
            if (!pack.isEmpty() && !catalog.packs().contains(pack)) pack = "";
            rebuildPacks();
        }
        var result = catalog.filter(new Selection(category, subtype, pack, query));
        return result.stream().map(CreativeInventoryCatalog.Entry::stack).toList();
    }
    private static Component categoryLabel(Category group) { return Component.translatable("creative.gwo.category." + group.name().toLowerCase(Locale.ROOT)); }
    private void rebuildCategoryItems() {
        categoryItems.clear();
        for (Category group : Category.values()) {
            var candidates = catalog.filter(new Selection(group, "", "", ""));
            // Only choose from installed, visible content. A pack without the preferred
            // example uses its own item of that category; an empty category has no icon.
            var entry = candidates.stream().filter(e -> PREFERRED_ITEMS.get(group).equals(e.metadata().id()))
                    .findFirst().orElse(candidates.isEmpty() ? null : candidates.getFirst());
            if (entry != null) categoryItems.put(group, entry.stack().copyWithCount(1));
        }
    }
    private static List<String> withAll(List<String> source) {
        List<String> types = new ArrayList<>(); types.add("");
        types.addAll(source);
        return List.copyOf(types);
    }
    private List<String> childTypes() { return expanded == Category.GUNS ? GUN_CHILDREN : PART_CHILDREN; }
    private void rebuildCategories() {
        categories.clear(); childBounds = null; double y = 58;
        for (Category group : Category.values()) {
            String id = group.name();
            categories.add(new Choice(id, categoryLabel(group), new Rect(0, y, 107, 34), category == group, false));
            y += 34;
            if (expanded == group) {
                List<String> types = childTypes(); int rows = layout.childRows(types.size());
                childOffset = Math.clamp(childOffset, 0, types.size() - rows);
                childBounds = new Rect(5, y, 95, rows * 22 + 11); y += 4;
                for (int i = childOffset; i < childOffset + rows; i++) {
                    String type = types.get(i);
                    Component label = Component.translatable(type.isEmpty() ? "creative.gwo.all_types" : "creative.gwo.type." + type);
                    categories.add(new Choice(id + "/" + type, label, new Rect(13, y, 81, 22), subtype.equals(type), true));
                    y += 22;
                }
                y += 7;
            }
            y += 4;
        }
        cursor = Math.min(cursor, categories.size() - 1);
    }
    private void chooseCategory(Choice choice) {
        String[] parts = choice.id.split("/", -1); Category next = Category.valueOf(parts[0]);
        if (parts.length == 1) {
            expanded = (next == Category.GUNS || next == Category.ATTACHMENTS) && expanded != next ? next : null;
            subtype = ""; childOffset = 0;
        } else subtype = parts[1];
        category = next; rebuildCategories(); host.gwo$applyFilter();
    }
    private void rebuildPacks() {
        packs.clear();
        packs.add(new Choice("", Component.translatable("creative.gwo.all_packs"), null, pack.isEmpty(), false));
        if (catalog != null) for (String name : catalog.packs()) packs.add(new Choice(name, packLabel(name), null, name.equals(pack), false));
        packPopupWidth = Math.clamp(packs.stream().mapToInt(c -> font.width(c.label)).max().orElse(0) * 2 + 52, 210, 380);
        packCursor = 0;
        for (int i = 0; i < packs.size(); i++) if (packs.get(i).selected) packCursor = i;
        revealPack();
    }
    private static Component packLabel(String name) {
        return CreativeInventoryCatalog.CORE_PACK.equals(name) ? Component.translatable("creative.gwo.core") : Component.literal(name);
    }
    private int packRows() { return Math.min(packs.size(), Math.max(1, Math.min(9, (int) ((layout.localY(layout.screenHeight - 8) - 141) / 34)))); }
    private Rect popupRect() { return new Rect(484 - packPopupWidth, 95, packPopupWidth, 46 + 34 * packRows()); }
    private Rect packRect(int row) { return new Rect(496 - packPopupWidth, 134 + row * 34, packPopupWidth - 24, 34); }
    private void revealPack() {
        packOffset = Math.clamp(packOffset, Math.max(0, packCursor - packRows() + 1), Math.min(packCursor, Math.max(0, packs.size() - packRows())));
    }
    private void choosePack() { pack = packs.get(packCursor).id; popup = false; rebuildPacks(); host.gwo$applyFilter(); }

    /** Only the newly added controls are drawn; vanilla renders its own frame and tabs. */
    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
        begin(g, 0, 0, 0);
        double mouseX = layout.localX(mx), mouseY = layout.localY(my);
        Rect filter = CreativeInventoryLayout.FILTER;
        bevel(g, filter, 2, filter.contains(mouseX, mouseY) || popup ? SELECTED : PAPER, false);
        icon(g, "filter", filter.x() + 5, filter.y() + 5, 16);
        if (!pack.isEmpty()) fill(g, filter.x() + 19, filter.y() + 3, 5, 5, TEXT);
        if (childBounds != null) {
            fill(g, childBounds.x(), childBounds.y(), childBounds.width(), childBounds.height(), PAPER);
            fill(g, childBounds.x(), childBounds.y(), 2, childBounds.height(), SHADOW);
            fill(g, childBounds.x(), childBounds.y() + childBounds.height() - 2, childBounds.width(), 2, SHADOW);
        }
        for (int i = 0; i < categories.size(); i++) {
            Choice c = categories.get(i); Rect r = c.bounds;
            boolean hover = r.contains(mouseX, mouseY) || isFocused() && !popup && cursor == i;
            if (c.child) {
                if (c.selected || hover) fill(g, r.x(), r.y(), r.width(), r.height(), SELECTED);
                text(g, Component.literal(trim(c.label.getString(), 78)), r.x() + 3, r.y() + 2, c.selected ? TEXT : SECONDARY);
            } else {
                bevel(g, r, 2, c.selected || hover ? SELECTED : PAPER, true);
                if (c.selected) fill(g, 104, r.y() + 2, 3, r.height() - 4, SELECTED);
                Category group = Category.valueOf(c.id);
                categoryItem(g, group, r.y());
                boolean expandable = group == Category.GUNS || group == Category.ATTACHMENTS;
                text(g, Component.literal(trim(c.label.getString(), expandable ? 47 : 64)), 38, r.y() + 8, TEXT);
                if (expandable) icon(g, expanded == group ? "chevron-down" : "chevron-right", 86, r.y() + 11, 12);
            }
        }
        if (childBounds != null && childTypes().size() > layout.childRows(childTypes().size())) {
            int count = childTypes().size(), rows = layout.childRows(count);
            double track = childBounds.height() - 10, thumb = Math.max(12, track * rows / count);
            fill(g, 97, childBounds.y() + 4, 2, track, SHADOW);
            fill(g, 97, childBounds.y() + 4 + (track - thumb) * childOffset / (count - rows), 2, thumb, 0xffffffff);
        }
        String path = categoryLabel(category).getString();
        if (!subtype.isEmpty()) path += " / " + Component.translatable("creative.gwo.type." + subtype).getString();
        text(g, Component.literal(trim(path, 104)), 0, 36, 0xffeeeeee);
        g.pose().popPose();
    }
    public void renderPackMenu(GuiGraphics g, int mx, int my) {
        if (!visible || !popup) return;
        // renderLabels is container-relative. Slots and stack counts are behind this
        // menu; the carried stack and Minecraft's tooltips are drawn in front.
        begin(g, layout.left, layout.top, 325);
        Rect r = popupRect();
        fill(g, r.x() + 4, r.y() + 5, r.width(), r.height(), 0x55000000); bevel(g, r, 2, PAPER, false);
        text(g, Component.translatable("creative.gwo.packs"), r.x() + 12, r.y() + 10, TEXT);
        bevel(g, new Rect(449, r.y() + 12, 23, 22), 2, PAPER, false);
        centered(g, Component.literal("×"), 460.5, r.y() + 14, TEXT);
        for (int row = 0; row < packRows(); row++) {
            int index = row + packOffset; Choice c = packs.get(index); Rect bounds = packRect(row);
            if (index == packCursor || layout.hit(bounds, mx, my)) fill(g, bounds.x(), bounds.y(), bounds.width(), bounds.height(), SELECTED);
            icon(g, c.selected ? "radio-on" : "radio-off", bounds.x() + 3, bounds.y() + 11, 12);
            text(g, Component.literal(trim(c.label.getString(), bounds.width() - 28)), bounds.x() + 23, bounds.y() + 8, TEXT);
        }
        g.pose().popPose();
    }
    public void renderControlTooltip(GuiGraphics g, int mx, int my) {
        if (!visible) return;
        if (!popup) {
            if (layout.hit(CreativeInventoryLayout.FILTER, mx, my)) g.renderTooltip(font, pack.isEmpty() ? Component.translatable("creative.gwo.filter_packs") : packLabel(pack), mx, my);
        } else {
            for (int row = 0; row < packRows(); row++) {
                Choice c = packs.get(row + packOffset); Rect bounds = packRect(row);
                if (layout.hit(bounds, mx, my) && font.width(c.label) * 2 > bounds.width() - 28) {
                    g.renderTooltip(font, c.label, mx, my);
                    break;
                }
            }
        }
    }
    public boolean controlsContain(double x, double y) {
        if (!visible) return false;
        if (popup || layout.hit(CreativeInventoryLayout.FILTER, x, y)) return true;
        for (Choice c : categories) if (layout.hit(c.bounds, x, y)) return true;
        if (childBounds != null && layout.hit(childBounds, x, y)) return true;
        return false;
    }
    public boolean contains(double x, double y) { return controlsContain(x, y); }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!visible) return false;
        if (popup) {
            if (button == 0) {
                boolean choice = false;
                for (int row = 0; row < packRows(); row++) if (layout.hit(packRect(row), x, y)) { packCursor = row + packOffset; choosePack(); choice = true; break; }
                if (!choice && (!layout.hit(popupRect(), x, y) || layout.hit(new Rect(449, 107, 23, 22), x, y))) popup = false;
            }
            capturedClick = true; return true;
        }
        if (layout.hit(CreativeInventoryLayout.FILTER, x, y)) {
            host.gwo$focus(this); if (button == 0) { popup = true; rebuildPacks(); } capturedClick = true; return true;
        }
        for (int i = 0; i < categories.size(); i++) if (layout.hit(categories.get(i).bounds, x, y)) {
            host.gwo$focus(this); if (button == 0) { cursor = i; chooseCategory(categories.get(i)); } capturedClick = true; return true;
        }
        if (childBounds != null && layout.hit(childBounds, x, y)) { capturedClick = true; return true; }
        return false;
    }
    public boolean releaseCaptured() { boolean captured = capturedClick; capturedClick = false; return captured; }
    public boolean capturesDrag() { return capturedClick || visible && popup; }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!visible) return false;
        if (popup) { packOffset = Math.clamp(packOffset - (int) Math.signum(dy), 0, Math.max(0, packs.size() - packRows())); return true; }
        if (childBounds != null && layout.hit(childBounds, x, y)) {
            var types = childTypes();
            childOffset = Math.clamp(childOffset - (int) Math.signum(dy), 0, types.size() - layout.childRows(types.size()));
            rebuildCategories(); return true;
        }
        return controlsContain(x, y);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!visible || !popup && !isFocused()) return false;
        if (popup && (key == 256 || key == 258)) { popup = false; return true; }
        List<Choice> choices = popup ? packs : categories; int current = popup ? packCursor : cursor;
        switch (key) {
            case 265 -> {
                if (!popup && choices.get(current).child && current > 0 && !choices.get(current - 1).child && childOffset > 0) { childOffset--; rebuildCategories(); }
                else current = Math.max(0, current - 1);
            }
            case 264 -> {
                if (!popup && choices.get(current).child && current + 1 < choices.size() && !choices.get(current + 1).child
                        && childOffset + layout.childRows(childTypes().size()) < childTypes().size()) { childOffset++; rebuildCategories(); }
                else current = Math.min(choices.size() - 1, current + 1);
            }
            case 266 -> current = Math.max(0, current - packRows());
            case 267 -> current = Math.min(choices.size() - 1, current + packRows());
            case 268 -> current = 0;
            case 269 -> current = choices.size() - 1;
            case 257, 335, 32 -> { if (popup) choosePack(); else chooseCategory(categories.get(cursor)); return true; }
            default -> { return popup; }
        }
        if (popup) { packCursor = current; revealPack(); } else cursor = current;
        return true;
    }
    public boolean blocksTyping() { return visible && popup; }
    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, popup ? packs.get(packCursor).label : categories.get(cursor).label);
        output.add(NarratedElementType.USAGE, Component.translatable("creative.gwo.list_usage"));
    }
    private void begin(GuiGraphics g, int offsetX, int offsetY, int z) {
        g.pose().pushPose();
        g.pose().translate(layout.originX - offsetX, layout.originY - offsetY, z);
        g.pose().scale((float) layout.scale, (float) layout.scale, 1);
    }
    private static void fill(GuiGraphics g, double x, double y, double w, double h, int color) { g.fill((int) Math.round(x), (int) Math.round(y), (int) Math.round(x + w), (int) Math.round(y + h), color); }
    private static void bevel(GuiGraphics g, Rect r, int border, int color, boolean outer) {
        if (outer) {
            fill(g, r.x() + 3, r.y(), r.width() - 6, r.height(), DARK);
            fill(g, r.x(), r.y() + 3, r.width(), r.height() - 6, DARK);
            fill(g, r.x() + 1, r.y() + 2, r.width() - 2, r.height() - 4, DARK);
            fill(g, r.x() + 2, r.y() + 1, r.width() - 4, r.height() - 2, DARK);
        } else fill(g, r.x(), r.y(), r.width(), r.height(), SHADOW);
        fill(g, r.x() + border, r.y() + border, r.width() - 2 * border, r.height() - 2 * border, color);
        int inset = outer ? border : 1;
        fill(g, r.x() + border, r.y() + border, r.width() - 2 * border, inset, 0xffffffff);
        fill(g, r.x() + border, r.y() + border, inset, r.height() - 2 * border, 0xffffffff);
        fill(g, r.x() + r.width() - border - inset, r.y() + border + inset, inset, r.height() - 2 * border - inset, SHADOW);
        fill(g, r.x() + border + inset, r.y() + r.height() - border - inset, r.width() - 2 * border - inset, inset, SHADOW);
    }
    private void text(GuiGraphics g, Component text, double x, double y, int color) {
        // Cancel the canvas' half scale and snap the origin to whole GUI pixels.
        // This preserves the player's native font, including resource-pack overrides.
        g.pose().pushPose();
        g.pose().translate((layout.x(x) - layout.originX) / layout.scale,
                (layout.y(y) - layout.originY) / layout.scale, 0);
        g.pose().scale(TEXT_SIZE / 9f, TEXT_SIZE / 9f, 1);
        g.drawString(font, text, 0, 0, color, color == 0xffeeeeee);
        g.pose().popPose();
    }
    private void centered(GuiGraphics g, Component text, double x, double y, int color) { text(g, text, x - font.width(text), y, color); }
    private String trim(String text, double width) {
        int available = (int) (width / 2);
        return font.width(text) <= available ? text : font.plainSubstrByWidth(text, Math.max(0, available - font.width("…"))) + "…";
    }
    private static void icon(GuiGraphics g, String name, double x, double y, int size) {
        g.blit(ResourceLocation.fromNamespaceAndPath("gwo", "textures/gui/creative/" + name + ".png"), (int) Math.round(x), (int) Math.round(y), size, size, 0, 0, 48, 48, 48, 48);
    }
    private void categoryItem(GuiGraphics g, Category group, double rowY) {
        ItemStack stack = categoryItems.get(group);
        if (stack == null || stack.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate((layout.x(2) - layout.originX) / layout.scale,
                (layout.y(rowY + 2) - layout.originY) / layout.scale, 100);
        g.pose().scale(2, 2, 1);
        // The same 16 GUI-pixel item renderer used by native slots and creative tabs.
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }
    private record Choice(String id, Component label, Rect bounds, boolean selected, boolean child) {}
}
