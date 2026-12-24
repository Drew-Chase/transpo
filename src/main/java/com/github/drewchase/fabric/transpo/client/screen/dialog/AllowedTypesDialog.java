package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.ScrollBar;
import com.github.drewchase.fabric.transpo.client.screen.SearchBox;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AllowAllTypes;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AllowType;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.portal.PortalTravel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Which entity types a portal lets through. */
@ClientOnly
public final class AllowedTypesDialog extends ControllerDialog {
    private static final int WIDTH = 224;
    private static final int HEIGHT = 148;
    private static final int COLUMNS = 11;
    private static final int VISIBLE_ROWS = 3;
    private static final int CELL = 18;
    private static final int GRID_Y = 48;
    private static final int TRACK_X = 208;
    private static final int BLOCKED_SHADE = 0xA08B8B8B;
    /** Things without a spawn egg or an item of the same name. */
    private static final Map<EntityType<?>, Item> ICONS = Map.of(EntityType.ITEM, Items.CHEST, EntityType.EXPERIENCE_ORB, Items.EXPERIENCE_BOTTLE, /*? if <1.21.2 {*/EntityType.BOAT, Items.OAK_BOAT, /*? if >=1.19 {*/EntityType.CHEST_BOAT, Items.OAK_CHEST_BOAT, /*?}*//*?}*/EntityType.FALLING_BLOCK, Items.SAND);

    private final EntityPortalScreen screen;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> matches = new ArrayList<>();
    private final ScrollBar scroll = new ScrollBar(Widgets.SCROLL_THUMB_WIDE, Widgets.SCROLL_THUMB_WIDE, VISIBLE_ROWS * CELL, VISIBLE_ROWS);
    private final SearchBox search;
    private Set<Integer> blocked = Set.of();
    private @Nullable PortalState shown;

    public AllowedTypesDialog(EntityPortalScreen screen) {
        super(shell("allowed_entity_types", WIDTH, HEIGHT), WIDTH, HEIGHT, EntityPortalScreen.text("types.title"));
        this.screen = screen;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Item icon = icon(type);
            if (icon != null && type != EntityType.PLAYER && !type.builtInRegistryHolder().is(PortalTravel.BLOCKED)) entries.add(new Entry(type, BuiltInRegistries.ENTITY_TYPE.getId(type), new ItemStack(icon), icon instanceof SpawnEggItem));
        }
        entries.sort(Comparator.comparing((Entry entry) -> !entry.living).thenComparing(entry -> entry.type.getDescription().getString()));
        search = new SearchBox(LEFT, 26, 208, EntityPortalScreen.text("types.search"), this::filter);
        child(search);
        addButton(EntityPortalScreen.text("types.allow_all"), LEFT, 120, 66, 20, () -> screen.send(new AllowAllTypes(true)));
        addButton(EntityPortalScreen.text("types.block_all"), 78, 120, 66, 20, () -> screen.send(new AllowAllTypes(false)));
        addButton(NetworkText.of("players.done"), 148, 120, 68, 20, screen::closeDialog);
        filter("");
    }

    private static @Nullable Item icon(EntityType<?> type) {
        Item egg = SpawnEggItem.byId(type)/*? if >=26.1 {*//*.map(net.minecraft.core.Holder::value).orElse(null)*//*?}*/;
        if (egg != null) return egg;
        if (ICONS.containsKey(type)) return ICONS.get(type);
        return BuiltInRegistries.ITEM.getOptional(BuiltInRegistries.ENTITY_TYPE.getKey(type)).orElse(null);
    }

    private void filter(String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        matches.clear();
        for (Entry entry : entries) {
            if (entry.type.getDescription().getString().toLowerCase(Locale.ROOT).contains(query)) matches.add(entry);
        }
        scroll.content((matches.size() + COLUMNS - 1) / COLUMNS);
        scroll.scrollTo(0);
    }

    @Override
    public void opened() {
        focus(search);
    }

    @Override
    protected void drawContent(Canvas context, int mouseX, int mouseY) {
        PortalState state = screen.state();
        if (state != null && state != shown) blocked = new HashSet<>(state.blocked());
        shown = state;
        long allowed = entries.stream().filter(entry -> !blocked.contains(entry.id)).count();
        Widgets.text(context, EntityPortalScreen.text("types.count", allowed, entries.size()), x + LEFT, y + 107, Widgets.MUTED);
        Entry hovered = entryAt(mouseX, mouseY);
        int first = scroll.offset() * COLUMNS;
        for (int i = first; i < Math.min(matches.size(), first + VISIBLE_ROWS * COLUMNS); i++) {
            Entry entry = matches.get(i);
            int left = x + LEFT + (i - first) % COLUMNS * CELL + 1;
            int top = y + GRID_Y + (i - first) / COLUMNS * CELL + 1;
            if (entry == hovered) Widgets.draw(context, Widgets.SLOT_HOVER, left, top);
            context.item(entry.icon, left, top);
            if (!blocked.contains(entry.id)) continue;
            // Items are drawn above the panel, so the mark goes above them.
            context.inFront(200, () -> {
                context.fill(left, top, left + 16, top + 16, BLOCKED_SHADE);
                Widgets.draw(context, Widgets.CROSS, left + 9, top + 9);
            });
        }
        scroll.draw(context, x + TRACK_X, y + GRID_Y);
    }

    private @Nullable Entry entryAt(double mouseX, double mouseY) {
        if (!isInside(mouseX, mouseY, LEFT, GRID_Y, COLUMNS * CELL, VISIBLE_ROWS * CELL)) return null;
        int index = (scroll.offset() + ((int) mouseY - GRID_Y) / CELL) * COLUMNS + ((int) mouseX - LEFT) / CELL;
        return index < matches.size() ? matches.get(index) : null;
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        Entry entry = entryAt(mouseX, mouseY);
        if (entry == null) return List.of();
        boolean isBlocked = blocked.contains(entry.id);
        String kind = !entry.living ? "types.object" : entry.type.getCategory() == MobCategory.MONSTER ? "types.hostile" : "types.friendly";
        return List.of(entry.type.getDescription(), EntityPortalScreen.text(kind).copy().withStyle(ChatFormatting.GRAY),
                EntityPortalScreen.text(isBlocked ? "types.blocked" : "types.allowed").copy().withStyle(isBlocked ? ChatFormatting.RED : ChatFormatting.GREEN),
                EntityPortalScreen.text(isBlocked ? "types.allow" : "types.block").copy().withStyle(ChatFormatting.YELLOW));
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        if (isInside(mouseX, mouseY, TRACK_X, GRID_Y, 8, VISIBLE_ROWS * CELL)) {
            scroll.grab(mouseY - GRID_Y);
            return true;
        }
        Entry entry = entryAt(mouseX, mouseY);
        if (entry == null) return false;
        UISounds.playButtonSound();
        screen.send(new AllowType(BuiltInRegistries.ENTITY_TYPE.getKey(entry.type), blocked.contains(entry.id)));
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

    private record Entry(EntityType<?> type, int id, ItemStack icon, boolean living) {
    }
}
