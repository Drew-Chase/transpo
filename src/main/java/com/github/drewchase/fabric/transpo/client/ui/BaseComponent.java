package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A part of a screen. Mouse positions given to it are relative to its own corner, except while drawing. */
@Environment(EnvType.CLIENT)
public abstract class BaseComponent {
    protected int x;
    protected int y;
    protected int width;
    protected int height;
    private Sizing horizontalSizing = Sizing.content();
    private Sizing verticalSizing = Sizing.content();
    private Positioning positioning = Positioning.LAYOUT;
    private Insets margins = Insets.NONE;
    private @Nullable String id;
    private @Nullable List<Component> tooltip;
    @Nullable ParentComponent parent;

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public BaseComponent sizing(Sizing horizontal, Sizing vertical) {
        horizontalSizing = horizontal;
        verticalSizing = vertical;
        changed();
        return this;
    }

    public BaseComponent horizontalSizing(Sizing sizing) {
        return sizing(sizing, verticalSizing);
    }

    public BaseComponent verticalSizing(Sizing sizing) {
        return sizing(horizontalSizing, sizing);
    }

    protected final Sizing horizontalSizing() {
        return horizontalSizing;
    }

    protected final Sizing verticalSizing() {
        return verticalSizing;
    }

    public BaseComponent positioning(Positioning positioning) {
        this.positioning = positioning;
        changed();
        return this;
    }

    final Positioning positioning() {
        return positioning;
    }

    public BaseComponent margins(Insets margins) {
        this.margins = margins;
        changed();
        return this;
    }

    final Insets margins() {
        return margins;
    }

    public BaseComponent id(String id) {
        this.id = id;
        return this;
    }

    final @Nullable String id() {
        return id;
    }

    public BaseComponent tooltip(Component text) {
        return tooltip(List.of(text));
    }

    public BaseComponent tooltip(List<Component> lines) {
        tooltip = List.copyOf(lines);
        return this;
    }

    public final boolean hasParent() {
        return parent != null;
    }

    /** What handles the keyboard and dragging for this component's tree, or null while it is not part of one. */
    protected @Nullable UiRoot root() {
        return parent == null ? null : parent.root();
    }

    /** Lays the whole tree out again. */
    protected final void changed() {
        UiRoot root = root();
        if (root != null) root.layout();
    }

    /** Sets the size, before the parent places its children. */
    void measure() {
        width = horizontalSizing.fitsContent() ? contentWidth() : horizontalSizing.size();
        height = verticalSizing.fitsContent() ? contentHeight() : verticalSizing.size();
    }

    void place(int x, int y) {
        this.x = x;
        this.y = y;
    }

    protected int contentWidth() {
        return 0;
    }

    protected int contentHeight() {
        return 0;
    }

    final int fullWidth() {
        return width + margins.horizontal();
    }

    final int fullHeight() {
        return height + margins.vertical();
    }

    public final boolean isInBoundingBox(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    public abstract void draw(Canvas canvas, int mouseX, int mouseY);

    public void drawTooltip(Canvas canvas, int mouseX, int mouseY) {
        if (tooltip != null && isInBoundingBox(mouseX, mouseY)) canvas.tooltip(Minecraft.getInstance().font, tooltip, mouseX, mouseY);
    }

    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        return false;
    }

    /** Only the focused component hears about releases and drags. */
    public boolean onMouseUp(double mouseX, double mouseY, int button) {
        return false;
    }

    public boolean onMouseDrag(double mouseX, double mouseY, double deltaX, double deltaY, int button) {
        return false;
    }

    public boolean onMouseScroll(double mouseX, double mouseY, double amount) {
        return false;
    }

    public boolean onKeyPress(int key, int scanCode, int modifiers) {
        return false;
    }

    public boolean onCharTyped(char character, int modifiers) {
        return false;
    }

    /** Whether a click on this gives it the focus. */
    public boolean canFocus() {
        return false;
    }

    /** Whether the Tab key stops here. */
    protected boolean isTabStop() {
        return false;
    }

    protected void onFocus(boolean focused) {
    }
}
