package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.UiRoot;
import com.github.drewchase.fabric.transpo.client.ui.VerticalAlignment;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public final class DialogStack {
    private static final int DIM = 0x99000000;
    private static final int DEPTH = 500;

    private final List<OpenDialog> dialogs = new ArrayList<>();
    private int width;
    private int height;

    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        dialogs.forEach(dialog -> dialog.root.resize(width, height));
    }

    public void open(ControllerDialog dialog) {
        UiRoot root = new UiRoot(width, height);
        root.content().surface(Surface.flat(DIM)).alignment(HorizontalAlignment.CENTER, VerticalAlignment.CENTER).child(dialog);
        dialogs.add(new OpenDialog(dialog, root));
        dialog.opened();
    }

    public void close() {
        if (!dialogs.isEmpty()) dialogs.remove(dialogs.size() - 1);
    }

    public void closeStale() {
        for (int i = 0; i < dialogs.size(); i++) {
            if (!dialogs.get(i).dialog.isStale()) continue;
            while (dialogs.size() > i) close();
        }
    }

    public <D extends ControllerDialog> void each(Class<D> type, Consumer<D> action) {
        for (OpenDialog open : dialogs) if (type.isInstance(open.dialog)) action.accept(type.cast(open.dialog));
    }

    public boolean isEmpty() {
        return dialogs.isEmpty();
    }

    private @Nullable OpenDialog top() {
        return dialogs.isEmpty() ? null : dialogs.get(dialogs.size() - 1);
    }

    public void draw(Canvas canvas, int mouseX, int mouseY) {
        OpenDialog top = top();
        if (top != null) canvas.inFront(DEPTH, () -> {
            top.root.draw(canvas, mouseX, mouseY);
            top.root.drawTooltip(canvas, mouseX, mouseY);
        });
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        OpenDialog top = top();
        if (top == null) return false;
        var focused = top.root.focused();
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) close();
        else if (enter && !(focused instanceof ButtonComponent)) top.dialog.submit();
        else top.root.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    public boolean charTyped(char character, int modifiers) {
        OpenDialog top = top();
        if (top != null) top.root.charTyped(character, modifiers);
        return top != null;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        OpenDialog top = top();
        if (top != null) top.root.mouseClicked(mouseX, mouseY, button);
        return top != null;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        OpenDialog top = top();
        if (top != null) top.root.mouseReleased(mouseX, mouseY, button);
        return top != null;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        OpenDialog top = top();
        if (top != null) top.root.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        return top != null;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        OpenDialog top = top();
        if (top != null) top.root.mouseScrolled(mouseX, mouseY, amount);
        return top != null;
    }

    private record OpenDialog(ControllerDialog dialog, UiRoot root) {
    }
}
