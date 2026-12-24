package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

@ClientOnly
public class FilterScreen extends SlotScreen<FilterMenu> {
    private static final ResourceLocation BACKGROUND = Transpo.vanilla("textures/gui/container/generic_54.png");
    private static final int TOP = 71;
    private static final int BOTTOM = 96;

    private ButtonComponent mode;
    private boolean allow;

    public FilterScreen(FilterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, TOP + BOTTOM);
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        mode = Components.button(Component.empty(), button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.allow() ? 1 : 0));
        mode.sizing(Sizing.fixed(50), Sizing.fixed(13));
        add(mode, imageWidth - 58, 3);
        update();
    }

    private void update() {
        allow = menu.allow();
        String key = "screen.transpo.filter." + (allow ? "allow" : "block");
        mode.setMessage(Component.translatable(key).withStyle(allow ? ChatFormatting.GREEN : ChatFormatting.RED));
        mode.tooltip(minecraft.font.getSplitter().splitLines(Component.translatable(key + ".desc"), 170, Style.EMPTY).stream().<Component>map(line -> Component.literal(line.getString(/*? if >=26.4 {*//*Integer.MAX_VALUE*//*?}*/))).toList());
    }

    @Override
    protected void containerTick() {
        if (allow != menu.allow()) update();
    }

    @Override
    protected void drawBackground(Canvas graphics) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, TOP, 256, 256);
        graphics.blit(BACKGROUND, leftPos, topPos + TOP, 0, 126, imageWidth, BOTTOM, 256, 256);
    }
}
