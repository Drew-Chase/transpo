package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
        onChanged(onSearch);
    }

    @Override
    public void draw(Canvas context, int mouseX, int mouseY) {
        super.draw(context, mouseX, mouseY);
        if (getValue().isEmpty() && !isFocused()) Widgets.draw(context, Widgets.SEARCH, x + 3, y + 4);
    }
}
