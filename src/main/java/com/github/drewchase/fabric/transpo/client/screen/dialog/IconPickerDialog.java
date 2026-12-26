package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.client.screen.PanelScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.ScrollBar;
import com.github.drewchase.fabric.transpo.client.screen.SearchBox;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.platform.Mods;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

@ClientOnly
public final class IconPickerDialog extends ControllerDialog {
    private final PanelScreen<?> screen;
    private static final int WIDTH = 224;
    private static final int HEIGHT = 184;
    private static final int COLUMNS = 11;
    private static final int VISIBLE_ROWS = 5;
    private static final int CELL = 18;
    private static final int GRID_Y = 48;
    private static final int TRACK_X = 208;

    private final Consumer<Item> onPick;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> matches = new ArrayList<>();
    private final ItemStack[] visible = new ItemStack[COLUMNS * VISIBLE_ROWS];
    private final ScrollBar scroll = new ScrollBar(Widgets.SCROLL_THUMB_WIDE, Widgets.SCROLL_THUMB_WIDE, VISIBLE_ROWS * CELL, VISIBLE_ROWS);
    private final String allItems;
    private final SearchBox search;
    private final ButtonComponent confirm;
    private Item selected;
    private String count = "";
    private int shownOffset = -1;

    IconPickerDialog(NetworkScreen<?> screen, Item selected, Consumer<Item> onPick) {
        this(screen, NetworkText.of("picker.title"), NetworkText.of("picker.all").getString(), BuiltInRegistries.ITEM, selected, onPick);
    }

    /** Offers only some items, under another title. */
    public IconPickerDialog(PanelScreen<?> screen, Component title, String corner, Iterable<Item> items, Item selected, Consumer<Item> onPick) {
        super(shell("icon_picker", WIDTH, HEIGHT), WIDTH, HEIGHT, title);
        this.screen = screen;
        allItems = corner;
        this.onPick = onPick;
        for (Item item : items) {
            if (item != Items.AIR) entries.add(new Entry(item, Vanilla.name(item).getString().toLowerCase(Locale.ROOT)));
        }
        search = new SearchBox(LEFT, 26, 208, NetworkText.of("picker.search"), this::filter);
        child(search);
        addButton(NetworkText.of("picker.back"), LEFT, 158, 102, 20, screen::closeDialog);
        confirm = addButton(Component.empty(), 114, 158, 102, 20, this::submit);
        select(selected == Items.AIR && !entries.isEmpty() ? entries.get(0).item : selected);
        filter("");
        for (int i = 0; i < matches.size(); i++) {
            if (matches.get(i).item == selected) scroll.reveal(i / COLUMNS, 1);
        }
    }

    private void filter(String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        matches.clear();
        for (Entry entry : entries) {
            if (entry.name.contains(query)) matches.add(entry);
        }
        count = Widgets.fit((query.isEmpty() ? NetworkText.of("picker.count", matches.size()) : NetworkText.of("picker.matches", matches.size(), text.strip())).getString(), 208);
        scroll.content((matches.size() + COLUMNS - 1) / COLUMNS);
        scroll.scrollTo(0);
        shownOffset = -1;
    }

    private void select(Item item) {
        selected = item;
        confirm.setMessage(Component.literal(Widgets.fit(NetworkText.of("picker.use", Vanilla.name(item)).getString(), 94)));
    }

    private void updateVisible() {
        if (shownOffset == scroll.offset()) return;
        shownOffset = scroll.offset();
        for (int i = 0; i < visible.length; i++) {
            int index = shownOffset * COLUMNS + i;
            visible[i] = index < matches.size() ? new ItemStack(matches.get(index).item) : ItemStack.EMPTY;
        }
    }

    @Override
    public void opened() {
        focus(search);
    }

    @Override
    public void submit() {
        onPick.accept(selected);
        screen.closeDialog();
    }

    @Override
    protected void drawContent(Canvas context, int mouseX, int mouseY) {
        updateVisible();
        Widgets.textRight(context, allItems, x + 216, y + 9, Widgets.MUTED);
        Widgets.text(context, count, x + LEFT, y + 143, Widgets.MUTED);
        int hovered = cellAt(mouseX, mouseY);
        for (int i = 0; i < visible.length; i++) {
            if (visible[i].isEmpty()) break;
            int cellX = x + LEFT + i % COLUMNS * CELL;
            int cellY = y + GRID_Y + i / COLUMNS * CELL;
            if (i == hovered) Widgets.draw(context, Widgets.SLOT_HOVER, cellX + 1, cellY + 1);
            context.item(visible[i], cellX + 1, cellY + 1);
        }
        for (int i = 0; i < visible.length; i++) {
            if (visible[i].is(selected)) Widgets.draw(context, Widgets.SLOT_SELECTED, x + LEFT + i % COLUMNS * CELL - 1, y + GRID_Y + i / COLUMNS * CELL - 1);
        }
        scroll.draw(context, x + TRACK_X, y + GRID_Y);
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        int cell = cellAt(mouseX, mouseY);
        if (cell < 0) return List.of();
        Item item = visible[cell].getItem();
        String namespace = BuiltInRegistries.ITEM.getKey(item).getNamespace();
        String mod = Mods.name(namespace);
        return List.of(Vanilla.name(item), Component.literal(mod).withStyle(ChatFormatting.BLUE));
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        if (isInside(mouseX, mouseY, TRACK_X, GRID_Y, 8, VISIBLE_ROWS * CELL)) {
            scroll.grab(mouseY - GRID_Y);
            return true;
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell < 0) return false;
        UISounds.playButtonSound();
        select(visible[cell].getItem());
        return true;
    }

    @Override
    public boolean onMouseDrag(double mouseX, double mouseY, double deltaX, double deltaY, int button) {
        return scroll.drag(mouseY - GRID_Y);
    }

    @Override
    public boolean onMouseUp(double mouseX, double mouseY, int button) {
        scroll.release();
        return true;
    }

    @Override
    public boolean onMouseScroll(double mouseX, double mouseY, double amount) {
        scroll.scrollTo(scroll.offset() - (int) Math.signum(amount));
        return true;
    }

    private int cellAt(double mouseX, double mouseY) {
        if (!isInside(mouseX, mouseY, LEFT, GRID_Y, COLUMNS * CELL, VISIBLE_ROWS * CELL)) return -1;
        int cell = ((int) mouseY - GRID_Y) / CELL * COLUMNS + ((int) mouseX - LEFT) / CELL;
        return visible[cell] == null || visible[cell].isEmpty() ? -1 : cell;
    }

    private record Entry(Item item, String name) {
    }
}
