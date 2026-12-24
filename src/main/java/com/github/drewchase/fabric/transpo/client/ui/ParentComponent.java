package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** A component with others inside. Children are clipped to it. */
@Environment(EnvType.CLIENT)
public abstract class ParentComponent extends BaseComponent {
    protected final List<BaseComponent> children = new ArrayList<>();
    protected Surface surface = Surface.NONE;
    protected Insets padding = Insets.NONE;
    protected HorizontalAlignment horizontalAlignment = HorizontalAlignment.LEFT;
    protected VerticalAlignment verticalAlignment = VerticalAlignment.TOP;
    @Nullable UiRoot root;

    protected ParentComponent(Sizing horizontal, Sizing vertical) {
        sizing(horizontal, vertical);
    }

    public ParentComponent surface(Surface surface) {
        this.surface = surface;
        return this;
    }

    public ParentComponent padding(Insets padding) {
        this.padding = padding;
        changed();
        return this;
    }

    public ParentComponent alignment(HorizontalAlignment horizontal, VerticalAlignment vertical) {
        horizontalAlignment = horizontal;
        verticalAlignment = vertical;
        changed();
        return this;
    }

    public ParentComponent horizontalAlignment(HorizontalAlignment alignment) {
        return alignment(alignment, verticalAlignment);
    }

    public ParentComponent verticalAlignment(VerticalAlignment alignment) {
        return alignment(horizontalAlignment, alignment);
    }

    public ParentComponent child(BaseComponent child) {
        return child(children.size(), child);
    }

    public ParentComponent child(int index, BaseComponent child) {
        children.add(index, child);
        child.parent = this;
        changed();
        return this;
    }

    public void removeChild(@Nullable BaseComponent child) {
        if (child == null || !children.remove(child)) return;
        child.parent = null;
        UiRoot root = root();
        if (root != null) root.removed(child);
        changed();
    }

    public List<BaseComponent> children() {
        return Collections.unmodifiableList(children);
    }

    @Override
    protected @Nullable UiRoot root() {
        return parent == null ? root : parent.root();
    }

    /** Finds a component further inside. The caller names one it put there, so a missing one is a mistake. */
    public <C extends BaseComponent> C childById(Class<C> type, String id) {
        C found = find(type, id);
        if (found == null) throw new IllegalArgumentException("No component with the ID " + id);
        return found;
    }

    private <C extends BaseComponent> @Nullable C find(Class<C> type, String id) {
        for (BaseComponent child : children) {
            if (id.equals(child.id())) return type.cast(child);
            C found = child instanceof ParentComponent nested ? nested.find(type, id) : null;
            if (found != null) return found;
        }
        return null;
    }

    final void visit(Consumer<BaseComponent> visitor) {
        for (BaseComponent child : children) {
            visitor.accept(child);
            if (child instanceof ParentComponent nested) nested.visit(visitor);
        }
    }

    /** The innermost component at a point of the screen. */
    final @Nullable BaseComponent at(double mouseX, double mouseY) {
        for (int i = children.size() - 1; i >= 0; i--) {
            BaseComponent child = children.get(i);
            if (child.isInBoundingBox(mouseX, mouseY)) return child instanceof ParentComponent nested ? nested.at(mouseX, mouseY) : child;
        }
        return isInBoundingBox(mouseX, mouseY) ? this : null;
    }

    @Override
    void measure() {
        for (BaseComponent child : children) child.measure();
        super.measure();
    }

    @Override
    void place(int x, int y) {
        super.place(x, y);
        for (BaseComponent child : children) {
            Positioning position = child.positioning();
            if (position.absolute()) child.place(x + padding.left() + child.margins().left() + position.x(), y + padding.top() + child.margins().top() + position.y());
        }
        placeFlow();
    }

    /** Places the children without a position of their own. */
    protected abstract void placeFlow();

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        surface.draw(canvas, this);
        drawChildren(canvas, mouseX, mouseY);
    }

    protected final void drawChildren(Canvas canvas, int mouseX, int mouseY) {
        canvas.enableScissor(x + padding.left(), y + padding.top(), x + width - padding.right(), y + height - padding.bottom());
        UiRoot root = root();
        // By index, because a button may change the children while they are drawn.
        for (int i = 0; i < children.size(); i++) {
            BaseComponent child = children.get(i);
            child.draw(canvas, mouseX, mouseY);
            if (root != null && root.isHighlighted(child)) canvas.outline(child.x, child.y, child.width, child.height, 0xFFFFFFFF);
        }
        canvas.disableScissor();
    }

    @Override
    public void drawTooltip(Canvas canvas, int mouseX, int mouseY) {
        super.drawTooltip(canvas, mouseX, mouseY);
        if (mouseX < x + padding.left() || mouseX >= x + width - padding.right() || mouseY < y + padding.top() || mouseY >= y + height - padding.bottom()) return;
        for (BaseComponent child : children) child.drawTooltip(canvas, mouseX, mouseY);
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        for (int i = children.size() - 1; i >= 0; i--) {
            BaseComponent child = children.get(i);
            if (child.isInBoundingBox(x + mouseX, y + mouseY) && child.onMouseDown(x + mouseX - child.x, y + mouseY - child.y, button)) return true;
        }
        return false;
    }

    @Override
    public boolean onMouseScroll(double mouseX, double mouseY, double amount) {
        for (int i = children.size() - 1; i >= 0; i--) {
            BaseComponent child = children.get(i);
            if (child.isInBoundingBox(x + mouseX, y + mouseY) && child.onMouseScroll(x + mouseX - child.x, y + mouseY - child.y, amount)) return true;
        }
        return false;
    }
}
