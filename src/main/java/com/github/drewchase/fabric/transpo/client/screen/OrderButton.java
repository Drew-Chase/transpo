package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@ClientOnly
public final class OrderButton {
    private static final int PROMPT = 0x7A7A7A;

    private final ButtonComponent button;
    private TransferOrder selected = TransferOrder.ROUND_ROBIN;

    public OrderButton(ButtonComponent button, Consumer<TransferOrder> send) {
        this.button = button;
        button.renderer((context, component) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, component);
            Sprite sprite = !component.active() ? selected.getDisabledIcon() : component.isHovered() ? selected.getHoverIcon() : selected.getIcon();
            Widgets.draw(context, sprite, component.x() + (component.width() - sprite.width()) / 2, component.y() + (component.height() - sprite.height()) / 2);
        });
        button.tooltip(tooltip());
        button.onPress(pressed -> send.accept(selected.next()));
        button.onOtherClick(mouseButton -> {
            if (mouseButton != InputConstants.MOUSE_BUTTON_RIGHT && mouseButton != InputConstants.MOUSE_BUTTON_MIDDLE) return false;
            UISounds.playButtonSound();
            send.accept(mouseButton == InputConstants.MOUSE_BUTTON_RIGHT ? selected.previous() : TransferOrder.ROUND_ROBIN);
            return true;
        });
    }

    public ButtonComponent button() {
        return button;
    }

    public void active(boolean active) {
        button.active(active);
    }

    public void select(TransferOrder order) {
        if (selected == order) return;
        selected = order;
        button.tooltip(tooltip());
    }

    private List<Component> tooltip() {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("screen.transpo.transfer_order.title"));
        for (TransferOrder order : TransferOrder.values()) {
            tooltip.add(Component.literal(order == selected ? "> " : "   ").append(order.displayName()).withStyle(order == selected ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        }
        tooltip.add(selected.description().withStyle(ChatFormatting.AQUA));
        for (String prompt : List.of("middle", "left", "right")) {
            tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt." + prompt).withStyle(style -> style.withColor(PROMPT)));
        }
        return tooltip;
    }
}
