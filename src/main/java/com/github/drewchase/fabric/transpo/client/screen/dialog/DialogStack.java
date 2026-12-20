package com.github.drewchase.fabric.transpo.client.screen.dialog;

import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.container.Containers;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.core.HorizontalAlignment;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.core.VerticalAlignment;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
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
        dialogs.forEach(dialog -> dialog.adapter.moveAndResize(0, 0, width, height));
    }

    public void open(ControllerDialog dialog) {
        OwoUIAdapter<FlowLayout> adapter = OwoUIAdapter.createWithoutScreen(0, 0, width, height, Containers::verticalFlow);
        adapter.rootComponent.child(dialog).surface(Surface.flat(DIM)).alignment(HorizontalAlignment.CENTER, VerticalAlignment.CENTER);
        adapter.inflateAndMount();
        dialogs.add(new OpenDialog(dialog, adapter));
        dialog.opened();
    }

    public void close() {
        if (!dialogs.isEmpty()) dialogs.remove(dialogs.size() - 1).adapter.dispose();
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

    public void dispose() {
        dialogs.forEach(dialog -> dialog.adapter.dispose());
    }

    private @Nullable OpenDialog top() {
        return dialogs.isEmpty() ? null : dialogs.get(dialogs.size() - 1);
    }

    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        OpenDialog top = top();
        if (top == null) return;
        context.pose().pushPose();
        context.pose().translate(0, 0, DEPTH);
        top.adapter.render(context, mouseX, mouseY, delta);
        context.pose().popPose();
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        OpenDialog top = top();
        if (top == null) return false;
        var focused = top.adapter.rootComponent.focusHandler().focused();
        boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) close();
        else if (enter && !(focused instanceof ButtonComponent)) top.dialog.submit();
        else top.adapter.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    public boolean charTyped(char character, int modifiers) {
        OpenDialog top = top();
        if (top != null) top.adapter.charTyped(character, modifiers);
        return top != null;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        OpenDialog top = top();
        if (top != null) top.adapter.mouseClicked(mouseX, mouseY, button);
        return top != null;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        OpenDialog top = top();
        if (top != null) top.adapter.mouseReleased(mouseX, mouseY, button);
        return top != null;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        OpenDialog top = top();
        if (top != null) top.adapter.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        return top != null;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        OpenDialog top = top();
        if (top != null) top.adapter.mouseScrolled(mouseX, mouseY, amount);
        return top != null;
    }

    private record OpenDialog(ControllerDialog dialog, OwoUIAdapter<FlowLayout> adapter) {
    }
}
