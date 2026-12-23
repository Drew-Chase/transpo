package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.block.VoidGeneratorBlock;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.menu.VoidGeneratorMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

@Environment(EnvType.CLIENT)
public class VoidGeneratorScreen extends AbstractContainerScreen<VoidGeneratorMenu> {
    private static final String KEY = "screen.transpo.void_generator.";
    private static final ResourceLocation BACKGROUND = new ResourceLocation("textures/gui/container/dispenser.png");
    private static final int GAUGE_X = 8;
    private static final int GAUGE_Y = 18;
    private static final int GAUGE_WIDTH = 14;
    private static final int GAUGE_HEIGHT = 52;
    private static final int TEXT_X = 74;
    private static final int TEXT_RIGHT = 168;

    public VoidGeneratorScreen(VoidGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, delta);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.literal(EnergyTransferKind.energy(menu.energy()) + " / " + EnergyTransferKind.energy(VoidGeneratorBlock.CAPACITY)), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        // The dispenser's nine slots make way for this screen's own one.
        graphics.fill(leftPos + 61, topPos + 16, leftPos + 115, topPos + 70, 0xFFC6C6C6);
        graphics.blit(BACKGROUND, leftPos + VoidGeneratorMenu.SLOT_X - 1, topPos + VoidGeneratorMenu.SLOT_Y - 1, 61, 16, 18, 18);
        int left = leftPos + GAUGE_X, top = topPos + GAUGE_Y, right = left + GAUGE_WIDTH, bottom = top + GAUGE_HEIGHT;
        graphics.fill(left, top, right, bottom, 0xFF373737);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, 0xFF1E1E22);
        int filled = (int) ((GAUGE_HEIGHT - 2L) * menu.energy() / VoidGeneratorBlock.CAPACITY);
        if (menu.energy() > 0) graphics.fillGradient(left + 1, bottom - 1 - Math.max(1, filled), right - 1, bottom - 1, 0xFFFF5A40, 0xFFA01005);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        boolean full = menu.energy() + VoidGeneratorBlock.ENERGY_PER_ITEM > VoidGeneratorBlock.CAPACITY;
        String status = full ? "full" : menu.itemsPerSecond() > 0 ? "working" : "idle";
        Widgets.text(graphics, Component.translatable(KEY + status), TEXT_X, 20, full ? 0xA0620A : menu.itemsPerSecond() > 0 ? 0x2E7D32 : Widgets.MUTED);
        row(graphics, "input", menu.itemsPerSecond() + "/s", 34);
        row(graphics, "output", menu.energyPerTick() + " E/t", 45);
        row(graphics, "worth", VoidGeneratorBlock.ENERGY_PER_ITEM + " E", 56);
    }

    private void row(GuiGraphics graphics, String key, String value, int y) {
        Widgets.text(graphics, Component.translatable(KEY + key), TEXT_X, y, Widgets.MUTED);
        Widgets.textRight(graphics, value, TEXT_RIGHT, y, Widgets.TEXT);
    }
}
