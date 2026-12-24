package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.CreateNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UpdateNetwork;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

@ClientOnly
public final class NetworkDialog extends ControllerDialog {
    private final NetworkScreen<?> screen;
    private static final int WIDTH = 224;
    /** How far the type switch moves everything below it. */
    private static final int TYPED_OFFSET = 34;
    private static final int TYPE_Y = 37;
    private static final int TYPE_STEP = 69;
    private static final int HEIGHT = 182;
    private static final int ICON_TOP = 70;
    private static final int ICON_STEP = 19;
    private static final int COLOR_TOP = 104;
    private static final int COLOR_STEP = 13;
    private static final int COLOR_SIZE = 11;
    private static final int ACCESS_TOP = 135;
    private static final int ACCESS_STEP = 61;
    private static final int HINT_X = 138;
    private static final Item[] DEFAULT_ICONS = {
            Items.HOPPER, Items.RAW_IRON, Items.IRON_INGOT, Items.WHEAT, Items.BLAZE_ROD,
            Items.BONE, Items.COAL, Items.DIAMOND, Items.ENDER_PEARL, Items.REDSTONE
    };

    private final @Nullable NetworkEntry network;
    private static final Item[] FLUID_ICONS = {
            Items.WATER_BUCKET, Items.LAVA_BUCKET, Items.MILK_BUCKET, Items.POWDER_SNOW_BUCKET, Items.BUCKET,
            Items.SPONGE, Items.PRISMARINE_SHARD, Items.MAGMA_CREAM, Items.HONEY_BOTTLE, Items.EXPERIENCE_BOTTLE
    };

    private static final Item[] ENERGY_ICONS = {
            Items.REDSTONE, Items.GLOWSTONE_DUST, Items.BLAZE_POWDER, Items.COAL, Items.LIGHTNING_ROD/*? if >=26.2 {*//*.weathering().unaffected()*//*?}*/,
            Items.COPPER_INGOT, Items.NETHER_STAR, Items.AMETHYST_SHARD, Items.REDSTONE_TORCH, Items.DAYLIGHT_DETECTOR
    };

    private static final Item[] ENTITY_ICONS = {
            Items.ENDER_PEARL, Items.ENDER_EYE, Items.NAME_TAG, Items.LEAD, Items.SADDLE,
            Items.MINECART, Items.OAK_BOAT, Items.ARMOR_STAND, Items.EMERALD, Items.ROTTEN_FLESH
    };
    /** New destinations have one more line, about the portal becoming the exit. */
    private static final int DESTINATION_HEIGHT = 196;
    private static final int DESTINATION_OFFSET = 13;
    private static final int EXIT_LINE_Y = 159;

    private final boolean typed;
    private final int offset;
    private final int iconY;
    private final int colorY;
    private final int accessY;
    private TransferType type;
    private ItemStack[] icons;
    private final Component[] labels = {NetworkText.of("dialog.name"), NetworkText.of("dialog.icon"), NetworkText.of("dialog.color"), NetworkText.of("dialog.access")};
    private final Component publicLabel = NetworkText.of("public");
    private final Component privateLabel = NetworkText.of("private");
    private final Component publicText;
    private final List<FormattedCharSequence> publicHint;
    private final List<FormattedCharSequence> privateHint = Widgets.font().split(NetworkText.of("dialog.private_hint"), 80);
    private final TextBoxComponent name;
    private final ButtonComponent confirm;
    private Item icon = Items.ENDER_PEARL;
    private DyeColor color = DyeColor.WHITE;
    private boolean isPublic = true;

    public NetworkDialog(NetworkScreen<?> screen, @Nullable NetworkEntry network) {
        this(screen, network, network == null && screen.types().size() > 1);
    }

    private NetworkDialog(NetworkScreen<?> screen, @Nullable NetworkEntry network, boolean typed) {
        super(shell(texture(screen, network, typed), WIDTH, height(screen, network, typed)), WIDTH, height(screen, network, typed), title(screen, network));
        this.screen = screen;
        this.network = network;
        this.typed = typed;
        publicText = isDestination(screen) ? EntityPortalScreen.text("dialog.public_hint") : NetworkText.of("dialog.public_hint");
        publicHint = Widgets.font().split(publicText, 80);
        offset = typed ? TYPED_OFFSET : 0;
        iconY = ICON_TOP + offset;
        colorY = COLOR_TOP + offset;
        accessY = ACCESS_TOP + offset;
        setType(network == null ? screen.defaultType() : network.type());
        name = addTextBox(LEFT, 36 + offset, 208, Network.MAX_NAME_LENGTH);

        ButtonComponent browse = addButton(Component.empty(), 198, iconY, 18, 18, () -> screen.open(new IconPickerDialog(screen, icon, this::setIcon)));
        browse.renderer((context, button) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, button);
            Sprite sprite = button.isHovered() ? Widgets.BROWSE_HOVER : Widgets.BROWSE;
            Widgets.draw(context, sprite, button.x() + 5, button.y() + 4);
        });
        browse.tooltip(List.of(NetworkText.of("dialog.browse"), NetworkText.of("dialog.browse.desc").copy().withStyle(ChatFormatting.GRAY)));

        if (network == null) {
            int buttonY = 158 + offset + (isDestination(screen) ? DESTINATION_OFFSET : 0);
            addButton(NetworkText.of("cancel"), LEFT, buttonY, 102, 20, screen::closeDialog);
            confirm = addButton(NetworkText.of("dialog.create.confirm"), 114, buttonY, 102, 20, this::submit);
        } else {
            addButton(NetworkText.of("cancel"), LEFT, 158, 66, 20, screen::closeDialog);
            addButton(NetworkText.of("dialog.delete"), 78, 158, 66, 20, () -> screen.open(new DeleteDialog(screen, network)));
            confirm = addButton(NetworkText.of("dialog.save"), 148, 158, 68, 20, this::submit);
            addButton(NetworkText.of("dialog.players"), HINT_X, accessY - 1, 78, 18, () -> screen.open(new MembersDialog(new NetworkMemberActions(screen, network.id()))))
                    .tooltip(NetworkText.of("dialog.players.desc"));
            color = network.color();
            isPublic = network.isPublic();
            setIcon(BuiltInRegistries.ITEM.byId(network.icon()));
        }
        confirm.active(false);
        name.onChanged(value -> confirm.active(!value.isBlank()));
    }

    private static boolean isDestination(NetworkScreen<?> screen) {
        return screen.types().contains(TransferType.ENTITY);
    }

    private static String texture(NetworkScreen<?> screen, @Nullable NetworkEntry network, boolean typed) {
        return typed ? "create_network_typed" : network == null && isDestination(screen) ? "new_destination" : "create_network";
    }

    private static int height(NetworkScreen<?> screen, @Nullable NetworkEntry network, boolean typed) {
        return typed ? HEIGHT + TYPED_OFFSET : network == null && isDestination(screen) ? DESTINATION_HEIGHT : HEIGHT;
    }

    private static Component title(NetworkScreen<?> screen, @Nullable NetworkEntry network) {
        String key = network == null ? "dialog.create" : "dialog.edit";
        return isDestination(screen) ? EntityPortalScreen.text(key) : NetworkText.of(key);
    }

    private void setType(TransferType type) {
        this.type = type;
        Item[] defaults = switch (type) {
            case ITEM -> DEFAULT_ICONS;
            case FLUID -> FLUID_ICONS;
            case ENERGY -> ENERGY_ICONS;
            case ENTITY -> ENTITY_ICONS;
        };
        icons = Arrays.stream(defaults).map(ItemStack::new).toArray(ItemStack[]::new);
        icon = defaults[0];
    }

    private void setIcon(Item icon) {
        this.icon = icon;
        for (ItemStack stack : icons) {
            if (stack.is(icon)) return;
        }
        icons[icons.length - 1] = new ItemStack(icon);
    }

    @Override
    public void opened() {
        if (network != null) {
            name.text(network.name());
            name.moveCursorToEnd();
        }
        focus(name);
    }

    @Override
    public boolean isStale() {
        return network != null && !screen.canEdit(network.id());
    }

    @Override
    public void submit() {
        if (name.getValue().isBlank()) return;
        ResourceLocation iconId = BuiltInRegistries.ITEM.getKey(icon);
        screen.send(network == null
                ? new CreateNetwork(type, name.getValue(), iconId, color.ordinal(), isPublic)
                : new UpdateNetwork(network.id(), name.getValue(), iconId, color.ordinal(), isPublic));
        screen.closeDialog();
    }

    @Override
    protected void drawContent(Canvas context, int mouseX, int mouseY) {
        int[] labelY = {26, 60, 94, 124};
        for (int i = 0; i < labels.length; i++) Widgets.text(context, labels[i], x + LEFT, y + labelY[i] + offset, Widgets.MUTED);
        if (typed) drawTypes(context);

        int hoveredIcon = iconAt(mouseX, mouseY);
        for (int i = 0; i < icons.length; i++) {
            int slotX = x + LEFT + i * ICON_STEP;
            if (i == hoveredIcon) Widgets.draw(context, Widgets.SLOT_HOVER, slotX + 1, y + iconY + 1);
            if (icons[i].is(icon)) Widgets.draw(context, Widgets.SLOT_SELECTED, slotX - 1, y + iconY - 1);
            context.item(icons[i], slotX + 1, y + iconY + 1);
        }
        Widgets.draw(context, Widgets.SWATCH_SELECTED, x + LEFT + color.ordinal() * COLOR_STEP - 2, y + colorY - 2);
        drawAccess(context);
    }

    private void drawTypes(Canvas context) {
        Widgets.text(context, NetworkText.of("dialog.type"), x + LEFT, y + 26, Widgets.MUTED);
        for (int i = 0; i < screen.types().size(); i++) {
            TransferType option = screen.types().get(i);
            int left = x + LEFT + 1 + i * TYPE_STEP;
            if (option == type) Widgets.draw(context, Widgets.TYPE_ACTIVE, left, y + TYPE_Y);
            Component label = NetworkText.name(option);
            int labelX = left + (TYPE_STEP - Widgets.font().width(label) - 11) / 2;
            Widgets.smallItem(context, NetworkText.icon(option), labelX, y + TYPE_Y + 4);
            context.drawString(Widgets.font(), label, labelX + 11, y + TYPE_Y + 4, option == type ? Widgets.WHITE : Widgets.INACTIVE, true);
        }
    }

    private void drawAccess(Canvas context) {
        Font font = Widgets.font();
        Widgets.draw(context, Widgets.ACCESS_ACTIVE, x + 9 + (isPublic ? 0 : ACCESS_STEP), y + accessY);
        context.drawCenteredString(font, publicLabel, x + 39, y + accessY + 4, isPublic ? Widgets.WHITE : Widgets.INACTIVE);
        int privateX = x + 70 + (ACCESS_STEP - font.width(privateLabel) - 8) / 2;
        Widgets.draw(context, isPublic ? Widgets.LOCK_INACTIVE : Widgets.LOCK, privateX, y + accessY + 5);
        context.drawString(font, privateLabel, privateX + 8, y + accessY + 4, isPublic ? Widgets.INACTIVE : Widgets.WHITE, true);
        if (network != null) return;
        if (isDestination(screen) && screen.canLink(TransferType.ENTITY)) {
            Widgets.draw(context, ControllerMode.OUTPUT.coloredArrow(), x + LEFT, y + EXIT_LINE_Y);
            Widgets.text(context, EntityPortalScreen.text("dialog.becomes_exit"), x + LEFT + 8, y + EXIT_LINE_Y, ControllerMode.OUTPUT.color());
        }
        List<FormattedCharSequence> hint = isPublic ? publicHint : privateHint;
        for (int i = 0; i < hint.size(); i++) context.drawString(font, hint.get(i), x + HINT_X, y + accessY + 9 * i, Widgets.MUTED, false);
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        int clickedIcon = iconAt(mouseX, mouseY);
        int clickedColor = colorAt(mouseX, mouseY);
        if (clickedIcon >= 0) icon = icons[clickedIcon].getItem();
        else if (clickedColor >= 0) color = DyeColor.byId(clickedColor);
        else if (isInside(mouseX, mouseY, 9, accessY, 2 * ACCESS_STEP, 16)) isPublic = mouseX < 9 + ACCESS_STEP;
        else if (typed && isInside(mouseX, mouseY, LEFT + 1, TYPE_Y, TYPE_STEP * screen.types().size(), 16)) setType(screen.types().get((int) (mouseX - LEFT - 1) / TYPE_STEP));
        else return false;
        UISounds.playButtonSound();
        return true;
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        int hoveredIcon = iconAt(mouseX, mouseY);
        if (hoveredIcon >= 0) return List.of(icons[hoveredIcon].getHoverName());
        int hoveredColor = colorAt(mouseX, mouseY);
        if (hoveredColor >= 0) return List.of(Component.translatable("color.minecraft." + DyeColor.byId(hoveredColor).getName()));
        if (network != null && isInside(mouseX, mouseY, 9, accessY, 2 * ACCESS_STEP, 16)) {
            return List.of(mouseX < 9 + ACCESS_STEP ? publicText : NetworkText.of("dialog.private_hint"));
        }
        return List.of();
    }

    private int iconAt(double mouseX, double mouseY) {
        return cellAt(mouseX, mouseY, iconY, ICON_STEP, 18, icons.length);
    }

    private int colorAt(double mouseX, double mouseY) {
        return cellAt(mouseX, mouseY, colorY, COLOR_STEP, COLOR_SIZE, DyeColor.values().length);
    }

    private static int cellAt(double mouseX, double mouseY, int y, int step, int size, int count) {
        if (!isInside(mouseX, mouseY, LEFT, y, step * count, size)) return -1;
        int offset = (int) mouseX - LEFT;
        return offset % step < size ? offset / step : -1;
    }
}
