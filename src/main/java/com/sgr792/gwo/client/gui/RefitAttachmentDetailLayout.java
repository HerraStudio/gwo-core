package com.sgr792.gwo.client.gui;

final class RefitAttachmentDetailLayout {
    static final int CARD_WIDTH = 96;
    static final int CARD_HEIGHT = 112;
    static final int REMOVE_CARD_WIDTH = 90;
    static final int CARD_GAP = 8;
    private static final int PAGE_ARROW_SIZE = 46;

    private final Rect title;
    private final Rect englishName;
    private final Rect reticlePreview;
    private final Rect statsPanel;
    private final Rect backButton;
    private final Rect removeCard;
    private final Rect leftArrow;
    private final Rect rightArrow;
    private final int cardStartX;
    private final int cardY;
    private final int pageCapacity;

    private RefitAttachmentDetailLayout(Rect title, Rect englishName, Rect reticlePreview, Rect statsPanel,
                                        Rect backButton,
                                        Rect removeCard, Rect leftArrow, Rect rightArrow,
                                        int cardStartX, int cardY, int pageCapacity) {
        this.title = title;
        this.englishName = englishName;
        this.reticlePreview = reticlePreview;
        this.statsPanel = statsPanel;
        this.backButton = backButton;
        this.removeCard = removeCard;
        this.leftArrow = leftArrow;
        this.rightArrow = rightArrow;
        this.cardStartX = cardStartX;
        this.cardY = cardY;
        this.pageCapacity = pageCapacity;
    }

    static RefitAttachmentDetailLayout create(int width, int height) {
        return create(width, height, 0, width, true);
    }

    static RefitAttachmentDetailLayout create(RefitUiTransform transform, boolean showRemove) {
        return create(RefitUiTransform.DESIGN_WIDTH, RefitUiTransform.DESIGN_HEIGHT,
                transform.windowLeft(), transform.windowRight(), showRemove);
    }

    private static RefitAttachmentDetailLayout create(int width, int height, int windowLeft, int windowRight,
                                                       boolean showRemove) {
        int margin = Math.max(18, Math.min(72, width / 24));
        int cardY = Math.max(310, height - 128);
        // Keep the full page's first slot and page size even when the last page has fewer cards.
        int stripInset = PAGE_ARROW_SIZE + 2 * CARD_GAP;
        int capacity = Math.max(1, (width - 2 * stripInset - REMOVE_CARD_WIDTH) / (CARD_WIDTH + CARD_GAP));
        int fullWidth = REMOVE_CARD_WIDTH + capacity * (CARD_WIDTH + CARD_GAP);
        int rowLeft = windowLeft + (width - fullWidth) / 2;
        Rect remove = new Rect(rowLeft, cardY, showRemove ? REMOVE_CARD_WIDTH : 0, CARD_HEIGHT);
        int cardStart = showRemove ? remove.right() + CARD_GAP : rowLeft;
        int arrowY = cardY + (CARD_HEIGHT - PAGE_ARROW_SIZE) / 2;
        Rect stats = new Rect(margin, Math.max(90, cardY - 202), 430, 198);
        return new RefitAttachmentDetailLayout(
                new Rect(margin, 38, Math.min(760, width - margin * 2), 48),
                new Rect(margin + 3, 52, Math.min(520, width - margin * 2), 22),
                new Rect(margin + 2, Math.min(92, stats.y() - 114), 104, 110),
                stats,
                new Rect(margin, 12, 90, 22),
                remove,
                new Rect(windowLeft + CARD_GAP, arrowY, PAGE_ARROW_SIZE, PAGE_ARROW_SIZE),
                new Rect(windowRight - CARD_GAP - PAGE_ARROW_SIZE, arrowY, PAGE_ARROW_SIZE, PAGE_ARROW_SIZE),
                cardStart,
                cardY,
                capacity);
    }

    Rect title() {
        return this.title;
    }

    Rect englishName() {
        return this.englishName;
    }

    Rect reticlePreview() {
        return this.reticlePreview;
    }

    Rect statsPanel() {
        return this.statsPanel;
    }

    Rect backButton() {
        return this.backButton;
    }

    Rect removeCard() {
        return this.removeCard;
    }

    Rect leftArrow() {
        return this.leftArrow;
    }

    Rect rightArrow() {
        return this.rightArrow;
    }

    int pageCapacity() {
        return this.pageCapacity;
    }

    boolean showArrows(int moduleCount) {
        return moduleCount > this.pageCapacity;
    }

    Rect reticlePreviewImage() {
        return reticlePreviewImage(this.reticlePreview);
    }

    static Rect reticlePreviewImage(Rect rect) {
        int topPadding = 24;
        int sidePadding = 8;
        int bottomPadding = 8;
        int availableWidth = Math.max(1, rect.width() - sidePadding * 2);
        int availableHeight = Math.max(1, rect.height() - topPadding - bottomPadding);
        int size = Math.min(availableWidth, availableHeight);
        int x = rect.x() + (rect.width() - size) / 2;
        int y = rect.y() + topPadding + (availableHeight - size) / 2;
        return new Rect(x, y, size, size);
    }

    static Rect reticlePreviewImage(Rect rect, float displayScale) {
        Rect bounds = reticlePreviewImage(rect);
        float scale = Math.max(0.1F, Math.min(1.0F, displayScale));
        int size = Math.max(1, Math.round(bounds.width() * scale));
        return new Rect(bounds.centerX() - size / 2, bounds.centerY() - size / 2, size, size);
    }

    Rect card(int indexOnPage) {
        return new Rect(this.cardStartX + indexOnPage * (CARD_WIDTH + CARD_GAP),
                this.cardY, CARD_WIDTH, CARD_HEIGHT);
    }

    record Rect(int x, int y, int width, int height) {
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
