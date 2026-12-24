package com.github.drewchase.fabric.transpo.client.ui;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

@ClientOnly
public class ButtonComponent extends BaseComponent {
    private Component message;
    private Consumer<ButtonComponent> onPress;
    private Renderer renderer = Renderer.VANILLA;
    private OtherClick onOtherClick = button -> false;
    private boolean active = true;
    private boolean hovered;

    ButtonComponent(Component message, Consumer<ButtonComponent> onPress) {
        this.message = message;
        this.onPress = onPress;
    }

    public ButtonComponent onPress(Consumer<ButtonComponent> onPress) {
        this.onPress = onPress;
        return this;
    }

    /** What the right and middle mouse buttons do. */
    public ButtonComponent onOtherClick(OtherClick onOtherClick) {
        this.onOtherClick = onOtherClick;
        return this;
    }

    public ButtonComponent renderer(Renderer renderer) {
        this.renderer = renderer;
        return this;
    }

    public ButtonComponent active(boolean active) {
        this.active = active;
        return this;
    }

    public boolean active() {
        return active;
    }

    public boolean isHovered() {
        return hovered;
    }

    public void setMessage(Component message) {
        this.message = message;
        if (horizontalSizing().fitsContent()) changed();
    }

    @Override
    protected int contentWidth() {
        return Minecraft.getInstance().font.width(message) + 8;
    }

    @Override
    protected int contentHeight() {
        return 20;
    }

    @Override
    public void draw(Canvas canvas, int mouseX, int mouseY) {
        hovered = isInBoundingBox(mouseX, mouseY);
        renderer.draw(canvas, this);
        Font font = Minecraft.getInstance().font;
        canvas.drawCenteredString(font, message, x + width / 2, y + (height - 8) / 2, active ? 0xFFFFFF : 0xA0A0A0);
    }

    @Override
    public void drawTooltip(Canvas canvas, int mouseX, int mouseY) {
        if (active) super.drawTooltip(canvas, mouseX, mouseY);
    }

    private void press() {
        UISounds.playButtonSound();
        onPress.accept(this);
    }

    @Override
    public boolean onMouseDown(double mouseX, double mouseY, int button) {
        if (!active) return false;
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return onOtherClick.click(button);
        press();
        return true;
    }

    @Override
    public boolean onKeyPress(int key, int scanCode, int modifiers) {
        // Enter, space and the Enter of the number pad.
        if (!active || key != InputConstants.KEY_RETURN && key != InputConstants.KEY_SPACE && key != InputConstants.KEY_NUMPADENTER) return false;
        press();
        return true;
    }

    @Override
    public boolean canFocus() {
        return true;
    }

    @Override
    protected boolean isTabStop() {
        return active;
    }

    @FunctionalInterface
    public interface OtherClick {
        boolean click(int button);
    }

    @FunctionalInterface
    public interface Renderer {
        ResourceLocation TEXTURE = Transpo.id("textures/gui/button.png");
        int SIZE = 64;
        int EDGE = 3;
        int CENTER = SIZE - 2 * EDGE;

        /** A stone button with 3 pixel edges. The texture holds normal, hovered and inactive below each other. */
        Renderer VANILLA = (canvas, button) -> {
            int v = !button.active ? 2 * SIZE : button.hovered ? SIZE : 0;
            for (int top = 0, height; top < button.height; top += height) {
                int fromV = part(top, button.height);
                height = length(top, button.height);
                for (int left = 0, width; left < button.width; left += width) {
                    int fromU = part(left, button.width);
                    width = length(left, button.width);
                    canvas.blit(TEXTURE, button.x + left, button.y + top, fromU, v + fromV, width, height, SIZE, 3 * SIZE);
                }
            }
        };

        private static int part(int at, int size) {
            return at == 0 ? 0 : at == size - EDGE ? SIZE - EDGE : EDGE;
        }

        private static int length(int at, int size) {
            return at == 0 || at == size - EDGE ? EDGE : Math.min(CENTER, size - EDGE - at);
        }

        void draw(Canvas canvas, ButtonComponent button);
    }
}
