package com.sgr792.gwo.client.gui;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class RefitArmoryLayout {
    private static final List<String> DISPLAY_ORDER = List.of(
            "sight", "laser", "muzzle", "barrel", "handguard", "underbarrel", "stock", "rear_grip", "magazine",
            "cosmetic", "ammo");
    private static final List<StatRow> STAT_ROWS = List.of(
            new StatRow("power", "gui.gwo.refit.armory.stat.power"),
            new StatRow("rpm", "gui.gwo.refit.armory.stat.rpm"),
            new StatRow("range", "gui.gwo.refit.armory.stat.range"),
            new StatRow("aim_accuracy", "gui.gwo.refit.armory.stat.aim_accuracy"),
            new StatRow("hip_accuracy", "gui.gwo.refit.armory.stat.hip_accuracy"),
            new StatRow("recoil", "gui.gwo.refit.armory.stat.recoil"),
            new StatRow("mobility", "gui.gwo.refit.armory.stat.mobility"),
            new StatRow("handling", "gui.gwo.refit.armory.stat.handling"));

    private final Rect statsPanel;
    private final List<SlotLayout> slots;

    private RefitArmoryLayout(Rect statsPanel, List<SlotLayout> slots) {
        this.statsPanel = statsPanel;
        this.slots = slots;
    }

    static RefitArmoryLayout create(int width, int height) {
        return create(width, height, DISPLAY_ORDER);
    }

    static RefitArmoryLayout create(int width, int height, List<String> visibleSlots) {
        return create(width, height, visibleSlots, width);
    }

    static RefitArmoryLayout create(RefitUiTransform transform, List<String> visibleSlots) {
        return create(RefitUiTransform.DESIGN_WIDTH, RefitUiTransform.DESIGN_HEIGHT, visibleSlots, transform.windowRight());
    }

    private static RefitArmoryLayout create(int width, int height, List<String> visibleSlots, int windowRight) {
        int statsWidth = Math.min(390, Math.max(300, width / 4));
        int statsHeight = 226;
        Rect stats = new Rect(30, Math.max(96, height - statsHeight - 30), statsWidth, statsHeight);
        int panelRight = windowRight - Math.max(18, Math.min(70, width / 32));
        int panelTop = Math.max(34, height / 28);
        List<String> orderedSlots = orderedSlots(visibleSlots);
        List<SlotLayout> slots = width >= 1280 || orderedSlots.size() * 44 > height - panelTop - 20
                ? wideSlots(width, panelRight, panelTop, orderedSlots)
                : narrowSlots(width, height, panelRight, panelTop, orderedSlots);
        return new RefitArmoryLayout(stats, slots.stream()
                .map(slot -> slot.clamp(windowRight, height))
                .toList());
    }

    private static List<String> orderedSlots(List<String> visibleSlots) {
        Set<String> remaining = new LinkedHashSet<>();
        if (visibleSlots != null) {
            visibleSlots.stream()
                    .filter(slot -> slot != null && !slot.isBlank())
                    .forEach(remaining::add);
        }
        List<String> ordered = new ArrayList<>();
        for (String slot : DISPLAY_ORDER) {
            if (remaining.remove(slot)) ordered.add(slot);
        }
        remaining.stream().sorted(String.CASE_INSENSITIVE_ORDER).forEach(ordered::add);
        return List.copyOf(ordered);
    }

    private static List<SlotLayout> wideSlots(int width, int panelRight, int panelTop,
                                               List<String> visibleSlots) {
        int cardWidth = overviewCardWidth(width);
        int columnGap = 12;
        int panelWidth = cardWidth * 2 + columnGap;
        int rowGap = 12;
        int cardHeight = 42;
        int panelX = Math.max(8, panelRight - panelWidth);
        int rightX = panelX + cardWidth + columnGap;
        int step = cardHeight + rowGap;
        List<SlotLayout> slots = new ArrayList<>(visibleSlots.size());
        for (int index = 0; index < visibleSlots.size(); index++) {
            int x = index % 2 == 0 ? panelX : rightX;
            int y = panelTop + step * (index / 2);
            slots.add(empty(visibleSlots.get(index), x, y, cardWidth, cardHeight));
        }
        return List.copyOf(slots);
    }

    private static List<SlotLayout> narrowSlots(int width, int height, int panelRight, int panelTop,
                                                 List<String> visibleSlots) {
        int cardWidth = overviewCardWidth(width);
        int cardHeight = 42;
        int count = Math.max(1, visibleSlots.size());
        int availableHeight = Math.max(cardHeight * count, height - panelTop - 20);
        int gap = count <= 1 ? 0
                : Math.max(2, Math.min(12, (availableHeight - cardHeight * count) / (count - 1)));
        int panelX = Math.max(8, panelRight - cardWidth);
        int step = cardHeight + gap;
        List<SlotLayout> slots = new ArrayList<>(visibleSlots.size());
        for (int index = 0; index < visibleSlots.size(); index++) {
            slots.add(empty(visibleSlots.get(index), panelX, panelTop + step * index, cardWidth, cardHeight));
        }
        return List.copyOf(slots);
    }

    private static int overviewCardWidth(int width) {
        return Math.min(220, Math.max(170, width / 9));
    }

    private static SlotLayout empty(String slot, int x, int y, int width, int height) {
        return new SlotLayout(slot, new Rect(x, y, width, height), true);
    }

    boolean showAmmoNumberPanel() {
        return false;
    }

    Rect statsPanel() {
        return this.statsPanel;
    }

    List<SlotLayout> slots() {
        return this.slots;
    }

    List<String> slotOrder() {
        return this.slots.stream()
                .map(SlotLayout::slot)
                .filter(slot -> !"ammo".equals(slot))
                .toList();
    }

    List<StatRow> statRows() {
        return STAT_ROWS;
    }

    SlotLayout slot(String slot) {
        return this.slots.stream().filter(layout -> layout.slot().equals(slot)).findFirst().orElse(null);
    }

    EmptySlotVisual emptySlotVisual(String slot) {
        SlotLayout layout = slot(slot);
        if (layout == null) return null;
        Rect circle = new Rect(layout.hitBox().x(), layout.hitBox().y() + 2, 30, 30);
        int centerX = circle.centerX();
        int centerY = circle.centerY();
        return new EmptySlotVisual(circle,
                Rect.fromCenter(centerX, centerY, 14, 2),
                Rect.fromCenter(centerX, centerY, 2, 14),
                new Rect(layout.hitBox().x() + 25, layout.hitBox().y() + 7,
                        Math.max(70, layout.hitBox().width() - 25), 22));
    }

    record SlotLayout(String slot, Rect hitBox, boolean emptyStyle) {
        SlotLayout clamp(int screenWidth, int screenHeight) {
            int x = Math.max(8, Math.min(this.hitBox.x(), screenWidth - this.hitBox.width() - 8));
            int y = Math.max(8, Math.min(this.hitBox.y(), screenHeight - this.hitBox.height() - 8));
            return new SlotLayout(this.slot, new Rect(x, y, this.hitBox.width(), this.hitBox.height()), this.emptyStyle);
        }
    }

    record StatRow(String id, String translationKey) {}

    record EmptySlotVisual(Rect circle, Rect plusHorizontal, Rect plusVertical, Rect label) {}

    record Rect(int x, int y, int width, int height) {
        static Rect fromCenter(int centerX, int centerY, int width, int height) {
            return new Rect(centerX - width / 2, centerY - height / 2, width, height);
        }

        int right() {
            return this.x + this.width;
        }

        int bottom() {
            return this.y + this.height;
        }

        int centerX() {
            return this.x + this.width / 2;
        }

        int centerY() {
            return this.y + this.height / 2;
        }

        boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < right() && mouseY >= this.y && mouseY < bottom();
        }
    }
}
