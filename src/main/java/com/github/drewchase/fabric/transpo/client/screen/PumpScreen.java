package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.entity.PumpBlockEntity.Status;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.FluidTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Insets;
import com.github.drewchase.fabric.transpo.client.ui.LabelComponent;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.VerticalAlignment;
import com.github.drewchase.fabric.transpo.menu.PumpMenu;
import com.github.drewchase.fabric.transpo.network.BusPackets.PumpState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

import java.text.DecimalFormat;
import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public class PumpScreen extends PanelScreen<PumpMenu> {
    private static final String KEY = "screen.transpo.pump.";
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0.##");
    private static final int PANEL_WIDTH = 196;
    private static final int GAUGE_HEIGHT = 66;
    private static final int TANK_WIDTH = 34;
    private static final int ENERGY_WIDTH = 14;
    private static final int INFO_WIDTH = PANEL_WIDTH - 16 - TANK_WIDTH - ENERGY_WIDTH - 12;
    private static final int TILE = 16;
    private static final int[] STATUS_COLORS = {Widgets.MUTED, 0x2E7D32, 0xA0620A, Widgets.ERROR};

    private final LabelComponent status = Components.label(Component.empty());
    private final Gauge tank = new Gauge(TANK_WIDTH);
    private final Gauge energy = new Gauge(ENERGY_WIDTH);
    private FluidVariant fluid = FluidVariant.blank();

    public PumpScreen(PumpMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void build(FlowLayout root) {
        PumpBlock pump = menu.pump();
        if (pump == null) return;
        FlowLayout info = Containers.verticalFlow(Sizing.fixed(INFO_WIDTH), Sizing.fixed(GAUGE_HEIGHT));
        info.gap(4);
        info.child(status);
        info.child(row("area", pump.size()));
        info.child(row("speed", Component.translatable(KEY + "speed.value", NUMBER.format(pump.bucketsPerSecond()))));
        info.child(row("cost", Component.translatable(KEY + "cost.value", PumpBlock.ENERGY_PER_BUCKET)));
        info.child(row("use", Component.translatable(KEY + "use.value", NUMBER.format(pump.energyUse()))));

        FlowLayout body = Containers.horizontalFlow(Sizing.content(), Sizing.content());
        body.gap(6);
        body.child(tank).child(energy).child(info);

        FlowLayout panel = Containers.verticalFlow(Sizing.fixed(PANEL_WIDTH), Sizing.content());
        panel.gap(6).surface(Surface.PANEL).padding(Insets.of(8));
        panel.child(Components.label(title).color(Widgets.TEXT));
        panel.child(body);
        root.child(panel);
    }

    private static FlowLayout row(String key, Component value) {
        FlowLayout row = Containers.horizontalFlow(Sizing.fixed(INFO_WIDTH), Sizing.content());
        LabelComponent label = Components.label(Component.translatable(KEY + key));
        label.color(Widgets.MUTED).horizontalSizing(Sizing.fixed(INFO_WIDTH - Widgets.font().width(value)));
        row.child(label).child(Components.label(value).color(Widgets.TEXT));
        return row;
    }

    public void show(PumpState state) {
        PumpBlock pump = menu.pump();
        if (pump == null || !state.pos().equals(menu.pos())) return;
        fluid = FluidVariant.of(BuiltInRegistries.FLUID.byId(state.fluid()));
        tank.fill = (double) state.amount() / pump.buffer();
        energy.fill = (double) state.energy() / pump.energyCapacity();
        Component name = fluid.isBlank() ? Component.translatable(KEY + "empty") : FluidVariantAttributes.getName(fluid);
        tank.tooltip(List.of(name, Component.literal(FluidTransferKind.buckets(state.amount()) + " / " + FluidTransferKind.buckets(pump.buffer())).withStyle(ChatFormatting.GRAY)));
        energy.tooltip(List.of(Component.translatable(KEY + "energy"), Component.literal(EnergyTransferKind.energy(state.energy()) + " / " + EnergyTransferKind.energy(pump.energyCapacity())).withStyle(ChatFormatting.GRAY)));
        Status shown = Status.values()[state.status()];
        status.text(Component.translatable(KEY + "status." + shown.name().toLowerCase(Locale.ROOT)));
        status.color(STATUS_COLORS[shown.ordinal()]);
    }

    /** A sunken gauge that fills upwards, with the pump's fluid or with energy. */
    private final class Gauge extends BaseComponent {
        private double fill;

        private Gauge(int width) {
            sizing(Sizing.fixed(width), Sizing.fixed(GAUGE_HEIGHT));
        }

        @Override
        public void draw(Canvas graphics, int mouseX, int mouseY) {
            graphics.fill(x, y, x + width, y + height, 0xFF373737);
            graphics.fill(x + 1, y + 1, x + width, y + height, 0xFFFFFFFF);
            graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF1E1E22);
            int inner = height - 2;
            int filled = fill <= 0 ? 0 : Math.max(1, (int) Math.round(Math.min(1, fill) * inner));
            int left = x + 1, right = x + width - 1, bottom = y + height - 1, top = bottom - filled;
            if (this == tank) drawFluid(graphics, left, top, right, bottom);
            else if (filled > 0) {
                graphics.fillGradient(left, top, right, bottom, 0xFFFF5A40, 0xFFA01005);
                graphics.fill(left, top, left + 2, bottom, 0x40FFFFFF);
            }
            for (int i = 1; i < 4; i++) {
                int mark = bottom - inner * i / 4;
                graphics.fill(right - Math.min(6, width / 3), mark, right, mark + 1, 0x90FFFFFF);
            }
        }

        private void drawFluid(Canvas graphics, int left, int top, int right, int bottom) {
            TextureAtlasSprite sprite = fluid.isBlank() || top >= bottom ? null : FluidVariantRendering.getSprite(fluid);
            if (sprite == null) return;
            int color = FluidVariantRendering.getColor(fluid);
            graphics.enableScissor(left, top, right, bottom);
            for (int tileY = bottom - TILE; tileY > top - TILE; tileY -= TILE) {
                for (int tileX = left; tileX < right; tileX += TILE) {
                    graphics.sprite(sprite, tileX, tileY, TILE, TILE, color);
                }
            }
            graphics.disableScissor();
        }
    }
}
