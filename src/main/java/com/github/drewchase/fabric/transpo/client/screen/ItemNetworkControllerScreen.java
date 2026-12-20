package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.screen.dialog.ControllerDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MembersDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.NetworkDialog;
import com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu;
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
import io.wispforest.owo.ui.container.Containers;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.StackLayout;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.core.HorizontalAlignment;
import io.wispforest.owo.ui.core.OwoUIAdapter;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.core.VerticalAlignment;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.github.drewchase.fabric.transpo.menu.ItemNetworkControllerMenu.ORDER_BUTTON_OFFSET;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class ItemNetworkControllerScreen extends BaseUIModelHandledScreen<FlowLayout, ItemNetworkControllerMenu> {

    private static final int DIM = 0x99000000;
    private static final int DISABLED = 0x66000000;
    private static final int DIALOG_DEPTH = 500;
    private static final int TOGGLE_TEXT_OFFSET = 8;

    private ControllerMode mode = ControllerMode.INPUT;
    private TransferOrder selectedOrder = TransferOrder.ROUND_ROBIN;

    private FlowLayout modeLine;
    private TextureComponent modeLineArrow;
    private LabelComponent modeLineLabel;
    private ButtonComponent orderButton;
    private ButtonComponent inputButton;
    private ButtonComponent outputButton;
    private ButtonComponent linkButton;
    private ButtonComponent editButton;
    private StackLayout panel;
    private FlowLayout emptyState;
    private NetworkListComponent list;
    private NetworkDetailComponent detail;

    private final List<OpenDialog> dialogs = new ArrayList<>();
    private final Map<UUID, NetworkEntry> networks = new HashMap<>();
    private final Map<UUID, Float> rates = new HashMap<>();
    private @Nullable UUID linked;
    private @Nullable UUID selected;
    private boolean restricted;
    private boolean loaded;
    private int secondsSinceTransfer = -1;

    public ItemNetworkControllerScreen(ItemNetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id("item_network_controller"));
        imageWidth = 320;
        imageHeight = 208;
    }

    @Override
    protected void init() {
        super.init();
        dialogs.forEach(dialog -> dialog.adapter.moveAndResize(0, 0, width, height));
        send(new RequestList());
    }

    @Override
    protected void build(FlowLayout rootComponent) {
        buildTransferOrderButton(rootComponent);
        buildInputOutputToggle(rootComponent);
        buildNetworks(rootComponent);
    }

    private void buildNetworks(FlowLayout rootComponent) {
        panel = rootComponent.childById(StackLayout.class, "panel");
        emptyState = rootComponent.childById(FlowLayout.class, "empty-state");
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

        for (int i = 0; i < dialogs.size(); i++) {
            if (!dialogs.get(i).dialog.isStale()) continue;
            while (dialogs.size() > i) closeDialog();
        }
        refresh();
    }

    public void showRates(NetworkRates packet) {
        rates.clear();
        for (NetworkRate rate : packet.rates()) rates.put(rate.id(), rate.rate());
        secondsSinceTransfer = packet.secondsSinceTransfer();
        list.rates(rates);
        refresh();
    }

    public void showMembers(NetworkMembers packet) {
        for (OpenDialog open : dialogs) {
            if (open.dialog instanceof MembersDialog members) members.show(packet);
        }
    }

    public void showMemberResult(MemberAdded packet) {
        for (OpenDialog open : dialogs) {
            if (open.dialog instanceof MembersDialog members) members.show(packet);
        }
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
        detail.show(network, isLinked, network == null ? 0 : rates.getOrDefault(selected, 0f), mode);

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

    public void open(ControllerDialog dialog) {
        OwoUIAdapter<FlowLayout> adapter = OwoUIAdapter.createWithoutScreen(0, 0, width, height, Containers::verticalFlow);
        adapter.rootComponent.child(dialog).surface(Surface.flat(DIM)).alignment(HorizontalAlignment.CENTER, VerticalAlignment.CENTER);
        adapter.inflateAndMount();
        dialogs.add(new OpenDialog(dialog, adapter));
        dialog.opened();
    }

    public void closeDialog() {
        if (!dialogs.isEmpty()) dialogs.remove(dialogs.size() - 1).adapter.dispose();
    }

    private @Nullable OpenDialog topDialog() {
        return dialogs.isEmpty() ? null : dialogs.get(dialogs.size() - 1);
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        OpenDialog top = topDialog();
        if (top == null) {
            super.render(context, mouseX, mouseY, delta);
            return;
        }
        super.render(context, -1, -1, delta);
        context.pose().pushPose();
        context.pose().translate(0, 0, DIALOG_DEPTH);
        top.adapter.render(context, mouseX, mouseY, delta);
        context.pose().popPose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        OpenDialog top = topDialog();
        OwoUIAdapter<?> adapter = top == null ? uiAdapter : top.adapter;
        io.wispforest.owo.ui.core.Component focused = adapter.rootComponent.focusHandler().focused();
        boolean typing = focused instanceof TextBoxComponent;
        boolean submitting = (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !(focused instanceof ButtonComponent);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && top != null) {
            closeDialog();
        } else if (keyCode == GLFW.GLFW_KEY_ESCAPE || top == null && !typing) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        } else if (top != null && submitting) {
            top.dialog.submit();
        } else {
            adapter.keyPressed(keyCode, scanCode, modifiers);
        }
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        OpenDialog top = topDialog();
        if (top == null) return super.charTyped(character, modifiers);
        top.adapter.charTyped(character, modifiers);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        OpenDialog top = topDialog();
        if (top == null) return super.mouseClicked(mouseX, mouseY, button);
        top.adapter.mouseClicked(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        OpenDialog top = topDialog();
        if (top == null) return super.mouseReleased(mouseX, mouseY, button);
        top.adapter.mouseReleased(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        OpenDialog top = topDialog();
        if (top == null) return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        top.adapter.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        OpenDialog top = topDialog();
        if (top == null) return super.mouseScrolled(mouseX, mouseY, amount);
        top.adapter.mouseScrolled(mouseX, mouseY, amount);
        return true;
    }

    @Override
    public void removed() {
        dialogs.forEach(dialog -> dialog.adapter.dispose());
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

        modeLineLabel.text(mode.desc());
        modeLineLabel.color(Color.ofRgb(mode.color()));
    }

    private void buildTransferOrderButton(FlowLayout rootComponent) {
        orderButton = rootComponent.childById(ButtonComponent.class, "transfer-order");
        assert orderButton != null;
        orderButton.renderer((context, button, delta) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, button, delta);
            Sprite sprite = selectedOrder.getIcon();
            if (!button.isActive()) sprite = selectedOrder.getDisabledIcon();
            else if (button.isHovered()) sprite = selectedOrder.getHoverIcon();

            Widgets.draw(context, sprite, button.getX() + (button.width() - sprite.width()) / 2, button.getY() + (button.height() - sprite.height()) / 2);
        });

        orderButton.tooltip(buildTransferOrderTooltip());
        orderButton.onPress(button -> sendOrder(selectedOrder.next()));
        orderButton.mouseDown().subscribe((mouseX, mouseY, mouseButtonId) -> {
            if (!orderButton.active()) return false;
            if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                UISounds.playButtonSound();
                sendOrder(selectedOrder.previous());
                return true;
            } else if (mouseButtonId == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                UISounds.playButtonSound();
                sendOrder(TransferOrder.ROUND_ROBIN);
                return true;
            }
            return false;
        });
    }

    private void setSelectedOrder(TransferOrder order) {
        if (this.selectedOrder.equals(order))return;
        this.selectedOrder = order;
        orderButton.tooltip(buildTransferOrderTooltip());
    }

    private List<Component> buildTransferOrderTooltip() {
        ArrayList<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("screen.transpo.transfer_order.title"));
        for (TransferOrder order : TransferOrder.values()) {
            if (order == selectedOrder) {
                tooltip.add(Component.literal("> ").append(order.displayName()).withStyle(ChatFormatting.YELLOW));
            } else {
                tooltip.add(Component.literal("   ").append(order.displayName()).withStyle(ChatFormatting.GRAY));
            }
        }
        tooltip.add(selectedOrder.description().withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.middle").withStyle(style -> style.withColor(0x7A7A7A)));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.left").withStyle(style -> style.withColor(0x7A7A7A)));
        tooltip.add(Component.translatable("screen.transpo.transfer_order.prompt.right").withStyle(style -> style.withColor(0x7A7A7A)));
        return tooltip;
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {

    }

    @Override
    protected void containerTick() {
        applyMode(menu.getMode());
        setSelectedOrder(menu.getOrder());
    }

    private record OpenDialog(ControllerDialog dialog, OwoUIAdapter<FlowLayout> adapter) {
    }
}
