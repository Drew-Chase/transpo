package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

@Environment(EnvType.CLIENT)
public class FilterScreen extends AbstractContainerScreen<FilterMenu> {
    private static final ResourceLocation BACKGROUND = new ResourceLocation("textures/gui/container/generic_54.png");
    private static final int TOP = 71;
    private static final int BOTTOM = 96;

    private Button mode;
    private boolean allow;

    public FilterScreen(FilterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = TOP + BOTTOM;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        mode = addRenderableWidget(Button.builder(Component.empty(), button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.allow() ? 1 : 0))
                .bounds(leftPos + imageWidth - 58, topPos + 3, 50, 13).build());
        update();
    }

    private void update() {
        allow = menu.allow();
        String key = "screen.transpo.filter." + (allow ? "allow" : "block");
        mode.setMessage(Component.translatable(key).withStyle(allow ? ChatFormatting.GREEN : ChatFormatting.RED));
        mode.setTooltip(Tooltip.create(Component.translatable(key + ".desc")));
    }

    @Override
    protected void containerTick() {
        if (allow != menu.allow()) update();
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, delta);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, TOP);
        graphics.blit(BACKGROUND, leftPos, topPos + TOP, 0, 126, imageWidth, BOTTOM);
    }
}
