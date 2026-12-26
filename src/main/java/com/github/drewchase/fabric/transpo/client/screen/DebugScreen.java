package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.DebugChannel.Mode;
import com.github.drewchase.fabric.transpo.client.screen.dialog.IconPickerDialog;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.StackLayout;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.menu.DebugMenu;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugRow;
import com.github.drewchase.fabric.transpo.network.DebugPackets.DebugState;
import com.github.drewchase.fabric.transpo.network.DebugPackets.SetDebugRow;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidTraits;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

/** What a debug block makes or deletes per tick: one section each for energy, items and fluid. Every change applies at once. */
@ClientOnly
public class DebugScreen extends PanelScreen<DebugMenu> {
    private static final String KEY = "screen.transpo.debug_block.";
    private static final String[] CHANNELS = {"energy", "items", "fluid"};
    private static final int WIDTH = 236;
    private static final int LEFT = 8;
    private static final int RIGHT = WIDTH - LEFT;
    private static final int TOP = 24;
    private static final int SECTION = 52;
    private static final int STEP = 44;
    private static final int BOX_WIDTH = 72;
    private static final int UNIT_WIDTH = 28;
    private static final int BOX_X = RIGHT - UNIT_WIDTH - BOX_WIDTH;

    private final Section[] sections = new Section[CHANNELS.length];

    public DebugScreen(DebugMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void build(FlowLayout root) {
        StackLayout panel = new StackLayout(Sizing.fixed(WIDTH), Sizing.fixed(TOP + SECTION * CHANNELS.length + 2));
        panel.surface(Surface.PANEL);
        panel.child(new Values());
        for (int i = 0; i < sections.length; i++) sections[i] = new Section(panel, i, TOP + i * SECTION);
        root.child(panel);
    }

    public void show(DebugState state) {
        if (!state.pos().equals(menu.pos()) || state.rows().size() != sections.length || sections[0] == null) return;
        for (int i = 0; i < sections.length; i++) sections[i].show(state.rows().get(i));
    }

    /** A number, which may end in k, m or b. Negative if it is none. */
    static long parse(String text) {
        String number = text.strip().toLowerCase(Locale.ROOT).replace("_", "").replace(",", "");
        long unit = number.endsWith("k") ? 1_000 : number.endsWith("m") ? 1_000_000 : number.endsWith("b") ? 1_000_000_000 : 1;
        if (unit > 1) number = number.substring(0, number.length() - 1).strip();
        if (!number.matches("\\d{1,10}(\\.\\d{1,9})?")) return -1;
        return Math.round(Double.parseDouble(number) * unit);
    }

    private static Map<Item, Fluid> buckets() {
        Map<Item, Fluid> buckets = new LinkedHashMap<>();
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if (Vanilla.bucket(fluid) != Items.AIR && fluid.isSource(fluid.defaultFluidState())) buckets.putIfAbsent(Vanilla.bucket(fluid), fluid);
        }
        return buckets;
    }

    private static String count(long number) {
        return String.format(Locale.ROOT, "%,d", number);
    }

    private static Component text(String key, Object... values) {
        return Component.translatable(KEY + key, values);
    }

    private final class Section {
        private final int channel;
        private final int top;
        private final Segments modes;
        private final TextBoxComponent amount;
        private final ButtonComponent pick;
        private final ButtonComponent any;
        private ItemStack icon = ItemStack.EMPTY;
        private DebugRow row = new DebugRow(0, 0, 0, 0, 0);
        private boolean filling;
        private boolean filled;

        private Section(StackLayout panel, int channel, int top) {
            this.channel = channel;
            this.top = top;
            List<Component> labels = List.of(text("off"), text("make"), text("delete"));
            IntConsumer onMode = mode -> send(mode, row.amount(), row.resource());
            modes = new Segments(RIGHT - STEP * labels.size() - 2, top + 4, STEP, labels, onMode);
            amount = Components.textBox(Sizing.fixed(BOX_WIDTH - 2));
            amount.positioning(Positioning.absolute(BOX_X, top + 21));
            amount.setMaxLength(14);
            amount.tooltip(text("amount.tooltip", count(DebugBlockEntity.most(channel))));
            amount.onChanged(this::typed);
            pick = Components.button(Component.empty(), button -> choose());
            pick.positioning(Positioning.absolute(LEFT + 20, top + 20)).sizing(Sizing.fixed(78), Sizing.fixed(18));
            any = Components.button(Component.literal("×"), button -> send(row.mode(), row.amount(), 0));
            any.positioning(Positioning.absolute(LEFT + 99, top + 20)).sizing(Sizing.fixed(16), Sizing.fixed(18));
            any.tooltip(text("any.tooltip"));
            panel.child(modes);
            panel.child(amount);
            if (channel == DebugBlockEntity.ENERGY) return;
            panel.child(pick);
            panel.child(any);
        }

        private void typed(String text) {
            if (filling) return;
            long number = parse(text);
            boolean valid = number >= 0 && number <= DebugBlockEntity.most(channel);
            amount.setTextColor(valid ? Widgets.LIGHT : 0xFF6060);
            if (valid) send(row.mode(), number, row.resource());
        }

        private void send(int mode, long number, int resource) {
            row = new DebugRow(mode, number, resource, row.rate(), row.total());
            Packets.sendToServer(new SetDebugRow(menu.pos(), channel, mode, number, resource));
        }

        private void choose() {
            if (channel == DebugBlockEntity.ITEMS) {
                open(new IconPickerDialog(DebugScreen.this, text("pick.item"), "", BuiltInRegistries.ITEM, BuiltInRegistries.ITEM.byId(row.resource()), item -> send(row.mode(), row.amount(), BuiltInRegistries.ITEM.getId(item))));
                return;
            }
            Map<Item, Fluid> buckets = buckets();
            Item now = Vanilla.bucket(BuiltInRegistries.FLUID.byId(row.resource()));
            open(new IconPickerDialog(DebugScreen.this, text("pick.fluid"), "", buckets.keySet(), now, bucket -> {
                if (buckets.containsKey(bucket)) send(row.mode(), row.amount(), BuiltInRegistries.FLUID.getId(buckets.get(bucket)));
            }));
        }

        private void show(DebugRow state) {
            row = state;
            modes.select(state.mode());
            if (!filled || !amount.isFocused()) {
                if (!filled || parse(amount.getValue()) != state.amount()) {
                    filling = true;
                    amount.text(Long.toString(state.amount()));
                    filling = false;
                    amount.setTextColor(Widgets.LIGHT);
                }
                filled = true;
            }
            any.active(state.resource() != 0 && state.mode() != Mode.MAKE.ordinal());
            Component name = text("any");
            icon = ItemStack.EMPTY;
            if (state.resource() != 0 && channel == DebugBlockEntity.ITEMS) {
                Item item = BuiltInRegistries.ITEM.byId(state.resource());
                name = Vanilla.name(item);
                icon = new ItemStack(item);
            } else if (state.resource() != 0) {
                Fluid fluid = BuiltInRegistries.FLUID.byId(state.resource());
                name = FluidTraits.name(FluidKey.of(fluid));
                icon = new ItemStack(Vanilla.bucket(fluid));
            }
            pick.setMessage(Component.literal(Widgets.fit(name.getString(), 70)));
            pick.tooltip(name);
        }

        private void draw(Canvas canvas, int x, int y) {
            Widgets.divider(canvas, x + LEFT, y + top - 2, WIDTH - 2 * LEFT);
            Widgets.text(canvas, text(CHANNELS[channel]), x + LEFT, y + top + 7, Widgets.TEXT);
            Widgets.text(canvas, text(CHANNELS[channel] + ".unit"), x + RIGHT - UNIT_WIDTH + 3, y + top + 25, Widgets.MUTED);
            if (channel != DebugBlockEntity.ENERGY) {
                Widgets.inset(canvas, x + LEFT, y + top + 20, 18, 18, 0xFF8B8B8B);
                if (!icon.isEmpty()) canvas.item(icon, x + LEFT + 1, y + top + 21);
            }
            if (row.mode() == Mode.OFF.ordinal()) return;
            String unit = " " + text(CHANNELS[channel] + ".unit").getString();
            Widgets.text(canvas, text("now", count(row.rate()) + unit), x + LEFT, y + top + 41, row.rate() > 0 ? 0x2E7D32 : Widgets.MUTED);
            Widgets.textRight(canvas, text("total", count(row.total())).getString(), x + RIGHT, y + top + 41, Widgets.MUTED);
        }
    }

    /** All that is only drawn. */
    private final class Values extends BaseComponent {
        private Values() {
            positioning(Positioning.absolute(0, 0));
            sizing(Sizing.fixed(WIDTH), Sizing.fixed(TOP + SECTION * CHANNELS.length + 2));
        }

        @Override
        public void draw(Canvas canvas, int mouseX, int mouseY) {
            Widgets.text(canvas, title, x + LEFT, y + 9, Widgets.TEXT);
            for (Section section : sections) section.draw(canvas, x, y);
        }
    }
}
