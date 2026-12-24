package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.client.screen.dialog.ControllerDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.DialogStack;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MembersDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.NetworkDialog;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.Channel;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRates;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestList;
import com.github.drewchase.fabric.transpo.network.NodePackets;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeGraph;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeList;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeValues;
import com.github.drewchase.fabric.transpo.network.NodePackets.Watch;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory.Range;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import io.wispforest.owo.ui.base.BaseUIModelHandledScreen;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.StackLayout;
import io.wispforest.owo.ui.core.Positioning;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** What the network screens share: the networks the server sent, what is linked and selected, and dialogs. */
@Environment(EnvType.CLIENT)
public abstract class NetworkScreen<M extends NetworkControllerMenu> extends BaseUIModelHandledScreen<FlowLayout, M> {
    private static final int TABS_X = 6;

    protected final Map<UUID, NetworkEntry> networks = new HashMap<>();
    protected final Map<UUID, Float> rates = new HashMap<>();
    protected final Map<UUID, NetworkRate> batteries = new HashMap<>();
    protected final Map<TransferType, ChannelState> channels = new EnumMap<>(TransferType.class);
    protected @Nullable UUID selected;
    private final DialogStack dialogs = new DialogStack();
    private boolean loaded;
    private Page page = Page.NETWORKS;
    private FlowLayout root;
    private StackLayout panel;
    private PageTabs tabs;
    private NodesPage nodes;
    private StatisticsPage statistics;
    private @Nullable Watch watched;

    protected NetworkScreen(M menu, Inventory inventory, Component title, String model, int width, int height) {
        super(menu, inventory, title, FlowLayout.class, Transpo.id(model));
        imageWidth = width;
        imageHeight = height;
    }

    @Override
    protected void init() {
        super.init();
        dialogs.resize(width, height);
        // The panel is centered, and the tabs sit on its top edge.
        tabs.positioning(Positioning.absolute((width - imageWidth) / 2 + TABS_X, (height - imageHeight) / 2 - PageTabs.HEIGHT + 3));
        send(new RequestList());
    }

    @Override
    protected void build(FlowLayout root) {
        this.root = root;
        buildPanel(root);
        panel = root.childById(StackLayout.class, "panel");
        nodes = new NodesPage(this, imageWidth, imageHeight);
        statistics = new StatisticsPage(this, imageWidth, imageHeight);
        tabs = new PageTabs(this::show, types().contains(TransferType.ENTITY));
        root.child(tabs);
    }

    /** Fills the component with the ID {@code panel}, which is what the Networks tab shows. */
    protected abstract void buildPanel(FlowLayout root);

    private StackLayout content(Page page) {
        return switch (page) {
            case NETWORKS -> panel;
            case NODES -> nodes;
            case STATISTICS -> statistics;
        };
    }

    public void show(Page page) {
        if (this.page == page) return;
        root.removeChild(content(this.page));
        this.page = page;
        root.child(0, content(page));
        tabs.select(page);
        refreshPages();
    }

    private void refreshPages() {
        NetworkEntry network = selected == null ? null : networks.get(selected);
        nodes.network(network);
        statistics.network(network, network == null ? null : batteries.get(selected));
        watch();
    }

    /** Tells the server what the open tab needs, if that changed. */
    void watch() {
        Watch watch = switch (page) {
            case NETWORKS -> null;
            case NODES -> nodes.watch();
            case STATISTICS -> statistics.watch();
        };
        if (Objects.equals(watch, watched)) return;
        watched = watch;
        send(watch != null ? watch : new Watch(Optional.empty(), false, NodePackets.WHOLE_NETWORK, false, Range.LIVE));
    }

    public void showNodes(NodeList packet) {
        nodes.show(packet);
        watch();
    }

    public void showNodeValues(NodeValues packet) {
        nodes.show(packet);
    }

    public void showGraph(NodeGraph packet) {
        if (page == Page.NODES) nodes.show(packet);
        else if (page == Page.STATISTICS) statistics.show(packet);
    }

    /** Called with a new list, after the shared state changed. {@code first} is true for the first one. */
    protected abstract void networksChanged(List<NetworkEntry> networks, boolean first);

    protected abstract void refresh();

    /** The type new networks start with. */
    public abstract TransferType defaultType();

    public void showNetworks(NetworkList packet) {
        networks.clear();
        packet.networks().forEach(network -> networks.put(network.id(), network));
        for (int i = 0; i < types().size(); i++) {
            Channel channel = packet.channels().get(i);
            int seconds = channel(types().get(i)).seconds();
            channels.put(types().get(i), new ChannelState(channel.linked().map(networks::get).orElse(null), channel.restricted(), seconds));
        }
        if (selected != null && !networks.containsKey(selected)) selected = null;
        if (!loaded) selected = types().stream().map(type -> channel(type).linked()).filter(Objects::nonNull).map(NetworkEntry::id).findFirst().orElse(null);
        networksChanged(packet.networks(), !loaded);
        loaded = true;
        dialogs.closeStale();
        refresh();
        refreshPages();
    }

    public void showRates(NetworkRates packet) {
        rates.clear();
        batteries.clear();
        for (NetworkRate rate : packet.rates()) {
            if (rate.rate() > 0) rates.put(rate.id(), rate.rate());
            if (rate.capacity() > 0) batteries.put(rate.id(), rate);
        }
        for (int i = 0; i < types().size(); i++) {
            ChannelState channel = channel(types().get(i));
            channels.put(types().get(i), new ChannelState(channel.linked(), channel.restricted(), packet.secondsSinceTransfer().get(i)));
        }
        refresh();
        refreshPages();
    }

    public void showMembers(NetworkMembers packet) {
        showMembers(packet.network(), packet.members());
    }

    protected void showMembers(UUID list, List<NetworkMember> members) {
        dialogs.each(MembersDialog.class, dialog -> dialog.show(list, members));
    }

    public void showMemberResult(MemberAdded packet) {
        showMemberResult(packet.network(), packet.name(), packet.result());
    }

    protected void showMemberResult(UUID list, String player, MemberResult result) {
        dialogs.each(MembersDialog.class, dialog -> dialog.show(list, player, result));
    }

    public void select(UUID network) {
        if (!networks.containsKey(network)) return;
        selected = network;
        refresh();
    }

    public List<TransferType> types() {
        return menu.types();
    }

    protected ChannelState channel(TransferType type) {
        return channels.getOrDefault(type, ChannelState.EMPTY);
    }

    protected boolean isLinked(NetworkEntry network) {
        return channel(network.type()).linked() == network;
    }

    /** Whether links of this type can be changed here. */
    public boolean canLink(TransferType type) {
        return !menu.handheld() && !channel(type).restricted();
    }

    public boolean canEdit(UUID network) {
        NetworkEntry entry = networks.get(network);
        return entry != null && entry.canEdit();
    }

    protected void create() {
        open(new NetworkDialog(this, null));
    }

    protected void edit(@Nullable UUID network) {
        if (network != null && canEdit(network)) open(new NetworkDialog(this, networks.get(network)));
    }

    public <R extends Record> void send(R packet) {
        ControllerNetworking.CHANNEL.clientHandle().send(packet);
    }

    protected void send(TransferType type, ControllerMode mode) {
        press(NetworkControllerMenu.button(type, mode));
    }

    protected void send(TransferType type, TransferOrder order) {
        press(NetworkControllerMenu.button(type, order));
    }

    private void press(int button) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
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
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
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

    public enum Page {
        NETWORKS, NODES, STATISTICS
    }

    /** What the server said about one type. A restricted channel is linked to a network this player may not use. */
    public record ChannelState(@Nullable NetworkEntry linked, boolean restricted, int seconds) {
        static final ChannelState EMPTY = new ChannelState(null, false, -1);
    }
}
