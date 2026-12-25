package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.VoidGeneratorBlock;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.menu.VoidGeneratorMenu;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

@ClientOnly
public class VoidGeneratorScreen extends SlotScreen<VoidGeneratorMenu> {
    private static final String KEY = "screen.transpo.void_generator.";
    private static final ResourceLocation BACKGROUND = Transpo.vanilla("textures/gui/container/dispenser.png");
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
    protected void drawForeground(Canvas canvas, int mouseX, int mouseY) {
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            canvas.tooltip(font, List.of(Component.literal(EnergyTransferKind.energy(menu.energy()) + " / " + EnergyTransferKind.energy(VoidGeneratorBlock.capacity()))), mouseX, mouseY);
        }
    }

    @Override
    protected void drawBackground(Canvas graphics) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        // The dispenser's nine slots make way for this screen's own one.
        graphics.fill(leftPos + 61, topPos + 16, leftPos + 115, topPos + 70, 0xFFC6C6C6);
        graphics.blit(BACKGROUND, leftPos + VoidGeneratorMenu.SLOT_X - 1, topPos + VoidGeneratorMenu.SLOT_Y - 1, 61, 16, 18, 18, 256, 256);
        int left = leftPos + GAUGE_X, top = topPos + GAUGE_Y, right = left + GAUGE_WIDTH, bottom = top + GAUGE_HEIGHT;
        graphics.fill(left, top, right, bottom, 0xFF373737);
        graphics.fill(left + 1, top + 1, right, bottom, 0xFFFFFFFF);
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, 0xFF1E1E22);
        int filled = (int) Math.min(GAUGE_HEIGHT - 2, (GAUGE_HEIGHT - 2L) * menu.energy() / VoidGeneratorBlock.capacity());
        if (menu.energy() > 0) graphics.fillGradient(left + 1, bottom - 1 - Math.max(1, filled), right - 1, bottom - 1, 0xFFFF5A40, 0xFFA01005);
        drawValues(graphics);
    }

    private void drawValues(Canvas graphics) {
        boolean full = menu.energy() + Settings.GENERATOR_ENERGY.get() > VoidGeneratorBlock.capacity();
        String status = !Settings.VOID_GENERATOR.on() ? "disabled" : full ? "full" : menu.itemsPerSecond() > 0 ? "working" : "idle";
        Widgets.text(graphics, Component.translatable(KEY + status), leftPos + TEXT_X, topPos + 20, full ? 0xA0620A : menu.itemsPerSecond() > 0 ? 0x2E7D32 : Widgets.MUTED);
        row(graphics, "input", menu.itemsPerSecond() + "/s", 34);
        row(graphics, "output", menu.energyPerTick() + " E/t", 45);
        row(graphics, "worth", Settings.GENERATOR_ENERGY.get() + " E", 56);
    }

    private void row(Canvas graphics, String key, String value, int y) {
        Widgets.text(graphics, Component.translatable(KEY + key), leftPos + TEXT_X, topPos + y, Widgets.MUTED);
        Widgets.textRight(graphics, value, leftPos + TEXT_RIGHT, topPos + y, Widgets.TEXT);
    }
}
