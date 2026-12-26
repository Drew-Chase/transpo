package com.github.drewchase.fabric.transpo.client.screen;

import org.jetbrains.annotations.Nullable;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.BatteryState;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Insets;
import com.github.drewchase.fabric.transpo.client.ui.LabelComponent;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.StackLayout;
import com.github.drewchase.fabric.transpo.client.ui.TextureComponent;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@ClientOnly
public class NetworkControllerScreen extends NetworkScreen<NetworkControllerMenu> {

    private static final ResourceLocation BACKGROUND = Transpo.id("textures/gui/item_network_controller.png");
    private static final int DISABLED = 0x66000000;
    private static final int TOGGLE_TEXT_OFFSET = 8;
    private static final int TOGGLE_SLOT_X = 208;
    private static final int TOGGLE_SLOT_Y = 5;
    private static final int TOGGLE_SLOT_WIDTH = 104;
    private static final int TOGGLE_SLOT_HEIGHT = 18;
    private static final int EDIT_X = 205;
    private static final int EDIT_WIDTH = 107;
    private static final int PANEL_COLOR = 0xFFC6C6C6;

    private final TransferType type;
    private ControllerMode mode = ControllerMode.INPUT;

    private FlowLayout modeToggle;
    private FlowLayout modeLine;
    private TextureComponent modeLineArrow;
    private LabelComponent modeLineLabel;
    private OrderButton orderButton;
    private ButtonComponent inputButton;
    private ButtonComponent outputButton;
    private ButtonComponent linkButton;
    private ButtonComponent editButton;
    private StackLayout panel;
    private FlowLayout emptyState;
    private NetworkListComponent list;
    private NetworkDetailComponent detail;
    private @Nullable BatteryState battery;

    public NetworkControllerScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 320, 208);
        type = menu.types().get(0);
    }

    @Override
    public TransferType defaultType() {
        return type;
    }

    @Override
    protected void buildPanel(StackLayout panel) {
        this.panel = panel;
        panel.child(Components.texture(BACKGROUND, 0, 0, 320, 208, 320, 208));
        detail = new NetworkDetailComponent(0, 0);
        panel.child(detail);
        panel.child(Components.label(title).color(Widgets.TEXT).positioning(Positioning.absolute(8, 9)));
        orderButton = new OrderButton(button(Component.empty(), 186, 5, 18, 18, () -> {
        }), order -> send(type, order));
        buildInputOutputToggle();
        buildNetworks();
        if (menu.batteryCapacity() > 0) {
            hideControllerOptions(NetworkText.of("battery.desc", EnergyTransferKind.energy(menu.batteryCapacity())));
            panel.child(new Gauge());
        }
        if (menu.handheld()) {
            hideControllerOptions(NetworkText.of("handheld.desc." + type.id()));
            panel.removeChild(linkButton);
            editButton.positioning(Positioning.absolute(EDIT_X, 164)).horizontalSizing(Sizing.fixed(EDIT_WIDTH));
        }
    }

    /** What the whole battery holds, however many blocks it has. */
    public void showBattery(BatteryState state) {
        battery = state;
        String key = state.count() > 1 ? "battery.stored.joined" : "battery.stored";
        modeLineLabel.text(NetworkText.of(key, EnergyTransferKind.energy(state.stored()), EnergyTransferKind.energy(state.capacity()), state.count()));
    }

    /** The charge of the battery, where a controller has its direction. */
    private final class Gauge extends BaseComponent {
        private Gauge() {
            positioning(Positioning.absolute(TOGGLE_SLOT_X, TOGGLE_SLOT_Y + 1));
            sizing(Sizing.fixed(TOGGLE_SLOT_WIDTH), Sizing.fixed(TOGGLE_SLOT_HEIGHT - 2));
        }

        @Override
        public void draw(Canvas context, int mouseX, int mouseY) {
            Widgets.energyBar(context, x, y, TOGGLE_SLOT_WIDTH, TOGGLE_SLOT_HEIGHT - 2, battery == null ? 0 : battery.stored(), battery == null ? 1 : battery.capacity());
            if (battery != null) context.drawCenteredString(Widgets.font(), Component.literal(NetworkText.percent(battery.stored(), battery.capacity())), x + TOGGLE_SLOT_WIDTH / 2, y + 4, Widgets.LIGHT);
        }
    }

    /** Batteries and handhelds have no direction and no transfer order. */
    private void hideControllerOptions(Component description) {
        panel.removeChild(orderButton.button());
        panel.removeChild(modeToggle);
        // The panel texture includes the slot the toggle sits in.
        panel.child(1, Components.box(Sizing.fixed(TOGGLE_SLOT_WIDTH), Sizing.fixed(TOGGLE_SLOT_HEIGHT), PANEL_COLOR).positioning(Positioning.absolute(TOGGLE_SLOT_X, TOGGLE_SLOT_Y)));
        modeLine.removeChild(modeLineArrow);
        modeLineLabel.text(description).color(Widgets.MUTED);
    }

    private ButtonComponent button(Component text, int x, int y, int width, int height, Runnable onPress) {
        ButtonComponent button = Components.button(text, pressed -> onPress.run());
        button.sizing(Sizing.fixed(width), Sizing.fixed(height)).positioning(Positioning.absolute(x, y));
        panel.child(button);
        return button;
    }

    private void buildNetworks() {
        button(Component.literal("+"), 172, 44, 20, 18, this::create);
        linkButton = button(NetworkText.of("link"), 205, 164, 51, 20, () -> {
            if (selected != null) send(isLinked(networks.get(selected)) ? new UnlinkNetwork(type) : new LinkNetwork(selected));
        });
        editButton = button(NetworkText.of("edit"), 260, 164, 52, 20, () -> edit(selected));
        list = NetworkListComponent.byColor(this::select, network -> List.of(NetworkText.of("tooltip.prompt")));
        panel.child(new SearchBox(8, 44, 162, NetworkText.of("search"), list::search));
        buildEmptyState();
        refresh();
    }

    /** What the list shows while there are no networks. */
    private void buildEmptyState() {
        StackLayout icon = new StackLayout(Sizing.content(), Sizing.content());
        icon.child(Components.texture(Widgets.SHEET, 0, 198, 18, 18, Widgets.SHEET_WIDTH, Widgets.SHEET_HEIGHT));
        icon.child(Components.item(new ItemStack(switch (type) {
            case FLUID -> Items.WATER_BUCKET;
            case ENERGY -> Items.REDSTONE;
            default -> Items.ENDER_PEARL;
        })).margins(new Insets(1, 0, 1, 0)));
        ButtonComponent create = Components.button(NetworkText.of("empty.scrollarea.cta"), button -> create());
        create.sizing(Sizing.fixed(90), Sizing.fixed(18)).margins(Insets.top(8));
        emptyState = Containers.verticalFlow(Sizing.fixed(184), Sizing.fixed(118));
        emptyState.horizontalAlignment(HorizontalAlignment.CENTER).positioning(Positioning.absolute(8, 66));
        emptyState.child(icon.margins(Insets.top(26)))
                .child(Components.label(NetworkText.of("empty.scrollarea.title")).shadow(true).margins(Insets.top(8)))
                .child(Components.label(NetworkText.of("empty.scrollarea.subtitle")).maxWidth(120).horizontalTextAlignment(HorizontalAlignment.CENTER)
                        .color(Widgets.LIGHT).shadow(true).lineHeight(8).margins(Insets.top(3)))
                .child(create);
    }

    @Override
    protected void networksChanged(List<NetworkEntry> entries, boolean first) {
        list.networks(entries, channels);
        panel.removeChild(entries.isEmpty() ? list : emptyState);
        if (entries.isEmpty() && !emptyState.hasParent()) panel.child(emptyState);
        if (!entries.isEmpty() && !list.hasParent()) panel.child(list);
        if (first && selected != null) list.reveal(networks.get(selected));
    }

    @Override
    public void select(UUID network) {
        super.select(network);
        if (networks.containsKey(network)) list.reveal(networks.get(network));
    }

    @Override
    protected void refresh() {
        NetworkEntry network = selected == null ? null : networks.get(selected);
        ChannelState channel = channel(type);
        boolean isLinked = network != null && isLinked(network);
        list.rates(rates, batteries);
        list.select(selected);
        list.mode(type, mode);
        detail.show(network, menu.handheld() ? null : isLinked, network == null ? 0 : rates.getOrDefault(selected, 0f), mode, network == null ? null : batteries.get(selected));

        if (menu.handheld()) detail.footer(NetworkText.count(networks.size()), Widgets.MUTED, -1);
        else if (channel.linked() != null) detail.footer(NetworkText.of("footer.linked", channel.linked().name()), Widgets.TEXT, channel.seconds());
        else detail.footer(NetworkText.of(channel.restricted() ? "footer.private" : "empty.footer"), Widgets.MUTED, -1);

        linkButton.setMessage(NetworkText.of(isLinked ? "unlink" : "link"));
        linkButton.active(network != null && !channel.restricted());
        editButton.active(network != null && network.canEdit());
        orderButton.active(!channel.restricted());
        inputButton.active(!channel.restricted());
        outputButton.active(!channel.restricted());
    }

    private void buildInputOutputToggle() {
        modeLineLabel = Components.label(Component.empty());
        modeLine = Containers.horizontalFlow(Sizing.content(), Sizing.content()).gap(4).child(modeLineLabel);
        modeLine.positioning(Positioning.absolute(8, 28));
        panel.child(modeLine);
        inputButton = toggleSegment(ControllerMode.INPUT);
        outputButton = toggleSegment(ControllerMode.OUTPUT);
        modeToggle = Containers.horizontalFlow(Sizing.content(), Sizing.content()).child(inputButton).child(outputButton);
        modeToggle.positioning(Positioning.absolute(210, 6));
        panel.child(modeToggle);
        updateModeLine();
    }

    private ButtonComponent toggleSegment(ControllerMode side) {
        ButtonComponent segment = Components.button(Component.empty(), pressed -> send(type, side));
        segment.sizing(Sizing.fixed(50), Sizing.fixed(16));
        return segment.renderer((context, button) -> {
            if (mode.equals(side)) {
                Widgets.draw(context, side.background(), button.x() - 1, button.y());
            }

            Sprite arrow = side.arrow(mode);

            Font font = Minecraft.getInstance().font;
            Component name = side.displayName();
            int groupWidth = TOGGLE_TEXT_OFFSET + font.width(name);
            int arrowX = button.x() + (button.width() - groupWidth + 2) / 2;
            int y = button.y() + 4;

            Widgets.draw(context, arrow, arrowX, y);
            context.drawString(font, name, arrowX + TOGGLE_TEXT_OFFSET, y, mode.activeTextColor(side), true);
            if (!button.active()) context.fill(button.x(), button.y(), button.x() + button.width(), button.y() + button.height(), DISABLED);
        });
    }

    private void applyMode(ControllerMode newMode) {
        if (this.mode.equals(newMode)) return;
        this.mode = newMode;
        updateModeLine();
        refresh();
    }

    private void updateModeLine() {
        Sprite arrowSprite = mode.coloredArrow();
        TextureComponent arrow = Components.texture(Widgets.SHEET, arrowSprite.u(), arrowSprite.v(), arrowSprite.width(), arrowSprite.height(), Widgets.SHEET_WIDTH, Widgets.SHEET_HEIGHT);
        modeLine.removeChild(modeLineArrow);
        modeLine.child(0, arrow);
        modeLineArrow = arrow;

        modeLineLabel.text(type == TransferType.ITEM ? mode.desc() : NetworkText.of(type.id() + "." + mode.name().toLowerCase(Locale.ROOT) + ".desc"));
        modeLineLabel.color(mode.color());
    }

    @Override
    protected void containerTick() {
        if (menu.handheld()) return;
        applyMode(menu.getMode(type));
        orderButton.select(menu.getOrder(type));
    }
}
