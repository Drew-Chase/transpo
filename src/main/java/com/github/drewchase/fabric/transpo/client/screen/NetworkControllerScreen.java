package com.github.drewchase.fabric.transpo.client.screen;

import io.wispforest.owo.ui.component.ItemComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.screen.dialog.DialogStack;
import com.github.drewchase.fabric.transpo.client.screen.dialog.ControllerDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MembersDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.NetworkDialog;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.component.TextBoxComponent;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu.ORDER_BUTTON_OFFSET;

import com.github.drewchase.fabric.transpo.transfer.TransferType;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class NetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, NetworkControllerMenu> {

    private static final int DISABLED = 0x66000000;
    private static final int TOGGLE_TEXT_OFFSET = 8;
    private static final int TOGGLE_SLOT_X = 208;
    private static final int TOGGLE_SLOT_Y = 5;
    private static final int TOGGLE_SLOT_WIDTH = 104;
    private static final int TOGGLE_SLOT_HEIGHT = 18;
    private static final int PANEL_COLOR = 0xC6C6C6;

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

    private final DialogStack dialogs = new DialogStack();
    private final Map<UUID, NetworkEntry> networks = new HashMap<>();
    private final Map<UUID, Float> rates = new HashMap<>();
    private final Map<UUID, NetworkRate> batteries = new HashMap<>();
    private @Nullable UUID linked;
    private @Nullable UUID selected;
    private boolean restricted;
    private boolean loaded;
    private int secondsSinceTransfer = -1;

    public NetworkControllerScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id("item_network_controller"));
        NetworkText.unit = menu.type() == TransferType.ITEM ? "" : "." + menu.type().id();
        imageWidth = 320;
        imageHeight = 208;
    }

    @Override
    protected void init() {
        super.init();
        dialogs.resize(width, height);
        send(new RequestList());
    }

    @Override
    protected void build(FlowLayout rootComponent) {
        orderButton = new OrderButton(rootComponent.childById(ButtonComponent.class, "transfer-order"), this::sendOrder);
        buildInputOutputToggle(rootComponent);
        buildNetworks(rootComponent);
        if (menu.batteryCapacity() > 0) hideControllerOptions(rootComponent.childById(FlowLayout.class, "mode-toggle"));
    }

    /** A battery has no direction and no transfer order. */
    private void hideControllerOptions(FlowLayout toggle) {
        panel.removeChild(orderButton.button());
        panel.removeChild(toggle);
        // The panel texture includes the slot the toggle sits in.
        panel.child(1, Components.box(Sizing.fixed(TOGGLE_SLOT_WIDTH), Sizing.fixed(TOGGLE_SLOT_HEIGHT)).fill(true).color(Color.ofRgb(PANEL_COLOR)).positioning(Positioning.absolute(TOGGLE_SLOT_X, TOGGLE_SLOT_Y)));
        modeLine.removeChild(modeLineArrow);
        modeLineLabel.text(NetworkText.of("battery.desc", EnergyTransferKind.energy(menu.batteryCapacity()))).color(Color.ofRgb(Widgets.MUTED));
    }

    private void buildNetworks(FlowLayout rootComponent) {
        panel = rootComponent.childById(StackLayout.class, "panel");
        emptyState = rootComponent.childById(FlowLayout.class, "empty-state");
        rootComponent.childById(LabelComponent.class, "title").text(title);
        if (menu.type() != TransferType.ITEM) emptyState.childById(ItemComponent.class, "empty-icon").stack(new ItemStack(menu.type() == TransferType.FLUID ? Items.WATER_BUCKET : Items.REDSTONE));
        linkButton = rootComponent.childById(ButtonComponent.class, "link");
        editButton = rootComponent.childById(ButtonComponent.class, "edit");
        assert panel != null;
        assert emptyState != null;
        assert linkButton != null;
        assert editButton != null;

        list = new NetworkListComponent(this::select);
        detail = new NetworkDetailComponent();
        panel.child(1, detail);
        panel.child(new SearchBox(8, 44, 162, NetworkText.of("search"), list::search));
        panel.removeChild(emptyState);

        rootComponent.childById(ButtonComponent.class, "new-network").onPress(button -> open(new NetworkDialog(this, null)));
        emptyState.childById(ButtonComponent.class, "create-network").onPress(button -> open(new NetworkDialog(this, null)));
        linkButton.onPress(button -> {
            if (selected != null) send(selected.equals(linked) ? new UnlinkNetwork() : new LinkNetwork(selected));
        });
        editButton.onPress(button -> {
            if (selected != null && canEdit(selected)) open(new NetworkDialog(this, networks.get(selected)));
        });
        refresh();
    }

    public void showNetworks(NetworkList packet) {
        networks.clear();
        packet.networks().forEach(network -> networks.put(network.id(), network));
        linked = packet.linked().orElse(null);
        restricted = packet.restricted();
        if (selected != null && !networks.containsKey(selected)) selected = null;
        if (!loaded) selected = linked;
        list.networks(packet.networks(), linked);

        panel.removeChild(networks.isEmpty() ? list : emptyState);
        if (networks.isEmpty() && !emptyState.hasParent()) panel.child(emptyState);
        if (!networks.isEmpty() && !list.hasParent()) panel.child(list);
        if (!loaded && selected != null) list.reveal(networks.get(selected));
        loaded = true;

        dialogs.closeStale();
        refresh();
    }

    public void showRates(NetworkRates packet) {
        rates.clear();
        batteries.clear();
        for (NetworkRate rate : packet.rates()) {
            if (rate.rate() > 0) rates.put(rate.id(), rate.rate());
            if (rate.capacity() > 0) batteries.put(rate.id(), rate);
        }
        secondsSinceTransfer = packet.secondsSinceTransfer();
        list.rates(rates);
        refresh();
    }

    public void showMembers(NetworkMembers packet) {
        dialogs.each(MembersDialog.class, dialog -> dialog.show(packet.network(), packet.members()));
    }

    public void showMemberResult(MemberAdded packet) {
        dialogs.each(MembersDialog.class, dialog -> dialog.show(packet.network(), packet.name(), packet.result()));
    }

    public void select(UUID network) {
        NetworkEntry entry = networks.get(network);
        if (entry == null) return;
        selected = network;
        list.reveal(entry);
        refresh();
    }

    private void refresh() {
        NetworkEntry network = selected == null ? null : networks.get(selected);
        boolean isLinked = network != null && selected.equals(linked);
        list.select(selected);
        list.mode(mode);
        detail.show(network, isLinked, network == null ? 0 : rates.getOrDefault(selected, 0f), mode, network == null ? null : batteries.get(selected));

        if (linked != null) detail.footer(NetworkText.of("footer.linked", networks.get(linked).name()), Widgets.TEXT, secondsSinceTransfer);
        else detail.footer(NetworkText.of(restricted ? "footer.private" : "empty.footer"), Widgets.MUTED, -1);

        linkButton.setMessage(NetworkText.of(isLinked ? "unlink" : "link"));
        linkButton.active(network != null && !restricted);
        editButton.active(network != null && network.canEdit());
        orderButton.active(!restricted);
        inputButton.active(!restricted);
        outputButton.active(!restricted);
    }

    public boolean canEdit(UUID network) {
        NetworkEntry entry = networks.get(network);
        return entry != null && entry.canEdit();
    }

    public <R extends Record> void send(R packet) {
        ControllerNetworking.CHANNEL.clientHandle().send(packet);
    }

    public TransferType type() {
        return menu.type();
    }

    public void open(ControllerDialog dialog) {
        dialogs.open(dialog);
    }

    public void closeDialog() {
        dialogs.close();
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        boolean covered = !dialogs.isEmpty();
        super.render(context, covered ? -1 : mouseX, covered ? -1 : mouseY, delta);
        dialogs.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (dialogs.keyPressed(keyCode, scanCode, modifiers)) return true;
        boolean typing = uiAdapter.rootComponent.focusHandler().focused() instanceof TextBoxComponent;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || !typing) return super.keyPressed(keyCode, scanCode, modifiers);
        uiAdapter.keyPressed(keyCode, scanCode, modifiers);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return dialogs.charTyped(character, modifiers) || super.charTyped(character, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return dialogs.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return dialogs.mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return dialogs.mouseDragged(mouseX, mouseY, button, deltaX, deltaY) || super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return dialogs.mouseScrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public void removed() {
        dialogs.dispose();
        super.removed();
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
        inputButton.onPress(b -> sendMode(ControllerMode.INPUT));
        outputButton.onPress(b -> sendMode(ControllerMode.OUTPUT));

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
        list.rates(rates);
        refresh();
    }

    private void sendMode(ControllerMode mode) {
        if (minecraft == null || minecraft.gameMode == null) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, mode.ordinal());
    }

    private void sendOrder(TransferOrder order) {
        if (minecraft == null || minecraft.gameMode == null) return;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, order.ordinal() + ORDER_BUTTON_OFFSET);
    }


    private void updateModeLine() {
        Sprite arrowSprite = mode.coloredArrow();
        TextureComponent arrow = Components.texture(Widgets.SHEET, arrowSprite.u(), arrowSprite.v(), arrowSprite.width(), arrowSprite.height(), Widgets.SHEET_WIDTH, Widgets.SHEET_HEIGHT);
        arrow.id("mode-line-arrow");
        modeLine.removeChild(modeLineArrow);
        modeLine.child(0, arrow);
        modeLineArrow = arrow;

        modeLineLabel.text(menu.type() == TransferType.ITEM ? mode.desc() : NetworkText.of(menu.type().id() + "." + mode.name().toLowerCase(Locale.ROOT) + ".desc"));
        modeLineLabel.color(Color.ofRgb(mode.color()));
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }

    @Override
    protected void containerTick() {
        applyMode(menu.getMode());
        orderButton.select(menu.getOrder());
    }
}
