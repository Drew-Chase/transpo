package com.github.drewchase.fabric.transpo.client.screen;

import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public final class SearchBox extends TextBoxComponent {
    private static final int HINT_COLOR = 0x808080;

    public SearchBox(int x, int y, int width, Component hint, Consumer<String> onSearch) {
        super(Sizing.fixed(width - 2));
        verticalSizing(Sizing.fixed(16));
        positioning(Positioning.absolute(x, y));
        setHint(Component.literal("  ").append(hint).withStyle(style -> style.withColor(HINT_COLOR)));
        onChanged().subscribe(onSearch::accept);
    }

    @Override
    public void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderWidget(context, mouseX, mouseY, delta);
        if (getValue().isEmpty() && !isFocused()) Widgets.draw(context, Widgets.SEARCH, getX() + 3, getY() + 4);
    }
}
