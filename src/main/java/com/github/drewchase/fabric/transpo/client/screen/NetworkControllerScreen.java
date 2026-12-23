package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.ItemComponent;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.component.TextureComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.StackLayout;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class NetworkControllerScreen extends NetworkScreen<NetworkControllerMenu> {

    private static final int DISABLED = 0x66000000;
    private static final int TOGGLE_TEXT_OFFSET = 8;
    private static final int TOGGLE_SLOT_X = 208;
    private static final int TOGGLE_SLOT_Y = 5;
    private static final int TOGGLE_SLOT_WIDTH = 104;
    private static final int TOGGLE_SLOT_HEIGHT = 18;
    private static final int EDIT_X = 205;
    private static final int EDIT_WIDTH = 107;
    private static final int PANEL_COLOR = 0xC6C6C6;

    private final TransferType type;
    private ControllerMode mode = ControllerMode.INPUT;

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

    public NetworkControllerScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "item_network_controller", 320, 208);
        type = menu.types().get(0);
    }

    @Override
    public TransferType defaultType() {
        return type;
    }

    @Override
    protected void buildPanel(FlowLayout rootComponent) {
        orderButton = new OrderButton(rootComponent.childById(ButtonComponent.class, "transfer-order"), order -> send(type, order));
        buildInputOutputToggle(rootComponent);
        buildNetworks(rootComponent);
        if (menu.batteryCapacity() > 0) hideControllerOptions(rootComponent, NetworkText.of("battery.desc", EnergyTransferKind.energy(menu.batteryCapacity())));
        if (menu.handheld()) {
            hideControllerOptions(rootComponent, NetworkText.of("handheld.desc." + type.id()));
            panel.removeChild(linkButton);
            editButton.positioning(Positioning.absolute(EDIT_X, 164)).horizontalSizing(Sizing.fixed(EDIT_WIDTH));
        }
    }

    /** Batteries and handhelds have no direction and no transfer order. */
    private void hideControllerOptions(FlowLayout rootComponent, Component description) {
        panel.removeChild(orderButton.button());
        panel.removeChild(rootComponent.childById(FlowLayout.class, "mode-toggle"));
        // The panel texture includes the slot the toggle sits in.
        panel.child(1, Components.box(Sizing.fixed(TOGGLE_SLOT_WIDTH), Sizing.fixed(TOGGLE_SLOT_HEIGHT)).fill(true).color(Color.ofRgb(PANEL_COLOR)).positioning(Positioning.absolute(TOGGLE_SLOT_X, TOGGLE_SLOT_Y)));
        modeLine.removeChild(modeLineArrow);
        modeLineLabel.text(description).color(Color.ofRgb(Widgets.MUTED));
    }

    private void buildNetworks(FlowLayout rootComponent) {
        panel = rootComponent.childById(StackLayout.class, "panel");
        emptyState = rootComponent.childById(FlowLayout.class, "empty-state");
        rootComponent.childById(LabelComponent.class, "title").text(title);
        if (type != TransferType.ITEM) emptyState.childById(ItemComponent.class, "empty-icon").stack(new ItemStack(type == TransferType.FLUID ? Items.WATER_BUCKET : Items.REDSTONE));
        linkButton = rootComponent.childById(ButtonComponent.class, "link");
        editButton = rootComponent.childById(ButtonComponent.class, "edit");
        assert panel != null;
        assert emptyState != null;
        assert linkButton != null;
        assert editButton != null;

        list = NetworkListComponent.byColor(this::select, network -> List.of(NetworkText.of("tooltip.prompt")));
        detail = new NetworkDetailComponent(0, 0);
        panel.child(1, detail);
        panel.child(new SearchBox(8, 44, 162, NetworkText.of("search"), list::search));
        panel.removeChild(emptyState);

        rootComponent.childById(ButtonComponent.class, "new-network").onPress(button -> create());
        emptyState.childById(ButtonComponent.class, "create-network").onPress(button -> create());
        linkButton.onPress(button -> {
            if (selected != null) send(isLinked(networks.get(selected)) ? new UnlinkNetwork(type) : new LinkNetwork(selected));
        });
        editButton.onPress(button -> edit(selected));
        refresh();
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
        list.rates(rates);
        list.select(selected);
        list.mode(type, mode);
        detail.show(network, menu.handheld() ? null : isLinked, network == null ? 0 : rates.getOrDefault(selected, 0f), mode, network == null ? null : batteries.get(selected));

        if (menu.handheld()) detail.footer(NetworkText.of("footer.count", networks.size()), Widgets.MUTED, -1);
        else if (channel.linked() != null) detail.footer(NetworkText.of("footer.linked", channel.linked().name()), Widgets.TEXT, channel.seconds());
        else detail.footer(NetworkText.of(channel.restricted() ? "footer.private" : "empty.footer"), Widgets.MUTED, -1);

        linkButton.setMessage(NetworkText.of(isLinked ? "unlink" : "link"));
        linkButton.active(network != null && !channel.restricted());
        editButton.active(network != null && network.canEdit());
        orderButton.active(!channel.restricted());
        inputButton.active(!channel.restricted());
        outputButton.active(!channel.restricted());
    }

    private void buildInputOutputToggle(FlowLayout rootComponent) {
        inputButton = rootComponent.childById(ButtonComponent.class, "input-toggle");
        outputButton = rootComponent.childById(ButtonComponent.class, "output-toggle");
        modeLine = rootComponent.childById(FlowLayout.class, "mode-line");
        modeLineArrow = rootComponent.childById(TextureComponent.class, "mode-line-arrow");
        modeLineLabel = rootComponent.childById(LabelComponent.class, "mode-line-label");

        assert inputButton != null;
        assert outputButton != null;

        inputButton.renderer(toggleSegmentRenderer(ControllerMode.INPUT));
        outputButton.renderer(toggleSegmentRenderer(ControllerMode.OUTPUT));
        inputButton.onPress(b -> send(type, ControllerMode.INPUT));
        outputButton.onPress(b -> send(type, ControllerMode.OUTPUT));

        updateModeLine();
    }

    private ButtonComponent.Renderer toggleSegmentRenderer(ControllerMode side) {

        return (context, button, delta) -> {

            if (mode.equals(side)) {
                Widgets.draw(context, side.background(), button.getX() - 1, button.getY());
            }

            Sprite arrow = side.arrow(mode);

            Font font = Minecraft.getInstance().font;
            Component name = side.displayName();
            int groupWidth = TOGGLE_TEXT_OFFSET + font.width(name);
            int arrowX = button.getX() + (button.width() - groupWidth + 2) / 2;
            int y = button.getY() + 4;

            Widgets.draw(context, arrow, arrowX, y);
            context.drawString(font, name, arrowX + TOGGLE_TEXT_OFFSET, y, mode.activeTextColor(side), true);
            if (!button.active()) context.fill(button.getX(), button.getY(), button.getX() + button.width(), button.getY() + button.height(), DISABLED);
        };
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
        arrow.id("mode-line-arrow");
        modeLine.removeChild(modeLineArrow);
        modeLine.child(0, arrow);
        modeLineArrow = arrow;

        modeLineLabel.text(type == TransferType.ITEM ? mode.desc() : NetworkText.of(type.id() + "." + mode.name().toLowerCase(Locale.ROOT) + ".desc"));
        modeLineLabel.color(Color.ofRgb(mode.color()));
    }

    @Override
    protected void containerTick() {
        if (menu.handheld()) return;
        applyMode(menu.getMode(type));
        orderButton.select(menu.getOrder(type));
    }
}
