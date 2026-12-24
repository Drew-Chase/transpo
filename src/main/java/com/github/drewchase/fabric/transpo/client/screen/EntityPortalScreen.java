package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.screen.dialog.AllowedTypesDialog;
import com.github.drewchase.fabric.transpo.client.screen.dialog.MemberActions;
import com.github.drewchase.fabric.transpo.client.screen.dialog.PortalDialog;
import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestList;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeKind;
import com.github.drewchase.fabric.transpo.network.PortalPackets.AddPortalMember;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destination;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destinations;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PickPortal;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalMemberResult;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeer;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeers;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PowerState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.RemovePortalMember;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetAllowed;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetRouting;
import com.github.drewchase.fabric.transpo.portal.Allowed;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalEnergy;
import com.github.drewchase.fabric.transpo.portal.PortalPower.NetworkState;
import com.github.drewchase.fabric.transpo.portal.Routing;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Sprite;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import io.wispforest.owo.ui.base.BaseComponent;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.Components;
import io.wispforest.owo.ui.container.Containers;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.StackLayout;
import io.wispforest.owo.ui.core.Color;
import io.wispforest.owo.ui.core.HorizontalAlignment;
import io.wispforest.owo.ui.core.Insets;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Positioning;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The screen of a portal: its destinations, who may enter, and the energy trips use. */
@Environment(EnvType.CLIENT)
public class EntityPortalScreen extends NetworkScreen<EntityPortalMenu> {
    private static final ResourceLocation BACKGROUND = Transpo.id("textures/gui/entity_portal.png");
    private static final ResourceLocation PLAYER_FACE = new ResourceLocation("textures/entity/player/wide/steve.png");
    private static final ResourceLocation PIG_FACE = new ResourceLocation("textures/entity/pig/pig.png");
    private static final UUID MEMBERS = new UUID(0, 1);
    private static final int WIDTH = 320;
    private static final int HEIGHT = 234;
    private static final int RIGHT = 312;
    private static final int BAR_X = 182;
    private static final int BAR_Y = 6;
    private static final int BAR_WIDTH = 130;
    private static final int BAR_HEIGHT = 14;
    private static final int STATUS_Y = 28;
    private static final int SEGMENT_X = 53;
    private static final int SEGMENT_Y = 45;
    private static final int SEGMENT_STEP = 60;
    private static final int LIST_Y = 92;
    private static final int FOOTER_Y = 221;

    private Map<UUID, Destination> destinations = Map.of();
    private @Nullable PortalState state;
    private List<PortalPeer> peers = List.of();
    private boolean listed;
    private StackLayout panel;
    private FlowLayout emptyState;
    private NetworkListComponent list;
    private NetworkDetailComponent detail;
    private ButtonComponent linkButton;
    private ButtonComponent editButton;
    private ButtonComponent colorButton;
    private ButtonComponent routingButton;
    private Status status = new Status("", "", Widgets.MUTED, null);

    public EntityPortalScreen(EntityPortalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "network_panel", WIDTH, HEIGHT);
    }

    public static Component text(String key, Object... args) {
        return Component.translatable("screen.transpo.entity_portal." + key, args);
    }

    /** Null until the server answered. */
    public @Nullable PortalState state() {
        return state;
    }

    @Override
    public TransferType defaultType() {
        return TransferType.ENTITY;
    }

    @Override
    protected void buildPanel(FlowLayout root) {
        panel = root.childById(StackLayout.class, "panel");
        panel.sizing(Sizing.fixed(WIDTH), Sizing.fixed(HEIGHT));
        panel.child(new Backdrop());
        detail = new NetworkDetailComponent(0, 26).noSelection(text("no_selection"));
        panel.child(detail);
        panel.child(new AllowedToggle());
        colorButton = button(Component.empty(), 148, 4, 18, 18, () -> open(new PortalDialog(this)));
        colorButton.renderer((context, button, delta) -> {
            ButtonComponent.Renderer.VANILLA.draw(context, button, delta);
            PortalDialog.swatch(context, color(), button.getX() + 4, button.getY() + 4, 10);
        });
        colorButton.tooltip(text("settings"));
        panel.child(colorButton);
        routingButton = button(Component.empty(), 122, 4, 24, 18, () -> {
            if (state != null) send(new SetRouting(state.routing().next()));
        });
        panel.child(routingButton);
        panel.child(button(text("edit_types"), 240, 44, 72, 18, () -> open(new AllowedTypesDialog(this))));
        list = NetworkListComponent.destinations(LIST_Y, this::select, network -> List.of(NetworkText.of("tooltip.prompt"))).onPick(node -> send(new PickPortal(node)));
        panel.child(new SearchBox(8, 70, 162, text("search"), list::search));
        panel.child(button(Component.literal("+"), 172, 70, 20, 18, this::create));
        emptyState = emptyState();
        linkButton = button(NetworkText.of("link"), 205, 190, 51, 20, this::link);
        editButton = button(NetworkText.of("edit"), 260, 190, 52, 20, () -> edit(selected));
        panel.child(linkButton);
        panel.child(editButton);
        refresh();
    }

    private static ButtonComponent button(Component text, int x, int y, int width, int height, Runnable onPress) {
        ButtonComponent button = Components.button(text, pressed -> onPress.run());
        button.sizing(Sizing.fixed(width), Sizing.fixed(height)).positioning(Positioning.absolute(x, y));
        return button;
    }

    private FlowLayout emptyState() {
        FlowLayout state = Containers.verticalFlow(Sizing.fixed(184), Sizing.fixed(118));
        state.horizontalAlignment(HorizontalAlignment.CENTER).positioning(Positioning.absolute(8, LIST_Y));
        state.gap(5).padding(Insets.top(22));
        state.child(Components.item(NetworkText.icon(TransferType.ENTITY)));
        state.child(Components.label(text("empty.title")).shadow(true));
        state.child(Components.label(text("empty.subtitle")).color(Color.ofRgb(Widgets.LIGHT)).shadow(true).maxWidth(140).horizontalTextAlignment(HorizontalAlignment.CENTER));
        ButtonComponent create = Components.button(text("dialog.create"), pressed -> create());
        create.sizing(Sizing.fixed(96), Sizing.fixed(18));
        return state.child(create);
    }

    /** The destination needs an exit, and this entrance can become it. */
    private boolean canBecomeExit(NetworkEntry network) {
        return isLinked(network) && network.outputs() == 0;
    }

    private void link() {
        NetworkEntry network = selected == null ? null : networks.get(selected);
        if (network != null) send(isLinked(network) && !canBecomeExit(network) ? new UnlinkNetwork(TransferType.ENTITY) : new LinkNetwork(selected));
    }

    private ControllerMode mode() {
        return menu.getMode(TransferType.ENTITY);
    }

    /** The color that stands for this portal. */
    public DyeColor color() {
        return state == null ? Portal.DEFAULT_COLOR : state.color();
    }

    /** The other portal of the destination that has this color, if any. */
    public @Nullable PortalPeer usedBy(DyeColor color) {
        return peers.stream().filter(peer -> peer.color() == color).findFirst().orElse(null);
    }

    /** The one this portal leads to, if there is only one. */
    private @Nullable PortalPeer leadsTo() {
        if (isPicking()) return picked();
        return mode() == ControllerMode.OUTPUT ? null : peers.stream().filter(peer -> peer.node().kind() == NodeKind.OUTPUT).findFirst().orElse(null);
    }

    public void showPortal(PortalState packet) {
        if (state == null || state.routing() != packet.routing()) showRouting(packet.routing());
        state = packet;
        showMembers(MEMBERS, packet.access().members());
        refresh();
    }

    public void showDestinations(Destinations packet) {
        destinations = packet.destinations().stream().collect(Collectors.toMap(Destination::network, Function.identity()));
        list.destinations(destinations);
        refresh();
    }

    public void showPeers(PortalPeers packet) {
        peers = packet.peers();
        refresh();
    }

    private void showRouting(Routing selected) {
        routingButton.setMessage(text("routing." + selected.id()));
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(text("routing"));
        for (Routing routing : Routing.values()) {
            boolean active = routing == selected;
            tooltip.add(Component.literal(active ? "> " : "   ").append(text("routing." + routing.id() + ".name")).withStyle(active ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        }
        tooltip.add(text("routing." + selected.id() + ".desc").copy().withStyle(ChatFormatting.AQUA));
        routingButton.tooltip(tooltip);
    }

    private boolean isPicking() {
        return state != null && state.routing() == Routing.PICKED;
    }

    private @Nullable PortalPeer picked() {
        return peers.stream().filter(PortalPeer::picked).findFirst().orElse(null);
    }

    public void showMemberResult(PortalMemberResult packet) {
        showMemberResult(MEMBERS, packet.name(), packet.result());
    }

    public MemberActions memberActions() {
        return new MemberActions() {
            @Override
            public UUID list() {
                return MEMBERS;
            }

            @Override
            public boolean editable() {
                return state != null && state.access().canEdit();
            }

            @Override
            public void request() {
                send(new RequestList());
            }

            @Override
            public void add(String name) {
                send(new AddPortalMember(name));
            }

            @Override
            public void remove(UUID player) {
                send(new RemovePortalMember(player));
            }

            @Override
            public void close() {
                closeDialog();
            }
        };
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
        ChannelState channel = channel(TransferType.ENTITY);
        boolean linked = network != null && isLinked(network);
        boolean picking = isPicking() && !peers.isEmpty();
        list.peers(picking ? peers : List.of());
        if (picking && !listed && channel.linked() != null) list.reveal(channel.linked());
        listed = picking;
        list.rates(rates);
        list.select(selected);
        list.mode(TransferType.ENTITY, mode());
        detail.show(network, linked, 0, mode(), null);
        if (network != null) detail.destination(network, destinations.get(network.id()), linked && mode() == ControllerMode.OUTPUT, state == null ? Long.MAX_VALUE : state.power().stored());
        if (linked && isPicking()) detail.picked(picked(), network.inputs() + network.outputs(), state.power().stored());
        linkButton.setMessage(network != null && canBecomeExit(network) ? text("make_exit") : !linked ? NetworkText.of("link") : mode() == ControllerMode.OUTPUT ? text("remove") : NetworkText.of("unlink"));
        linkButton.active(network != null && !channel.restricted());
        editButton.active(network != null && network.canEdit());
        colorButton.active(state != null);
        routingButton.active(state != null);
        status = status(channel);
        updateFooter(channel);
    }

    private Status status(ChannelState channel) {
        if (channel.restricted()) return new Status(text("status.private").getString(), "", Widgets.MUTED, null);
        NetworkEntry linked = channel.linked();
        if (linked == null) return new Status(text("status.unlinked").getString(), "", Widgets.MUTED, null);
        if (state == null) return new Status("", "", Widgets.MUTED, null);
        boolean exit = mode() == ControllerMode.OUTPUT;
        PortalPeer picked = picked();
        if (isPicking() && picked == null) return warning(text("status.pick"), "");
        if (isPicking() && !picked.open()) return warning(text("status.closed"), "");
        if (!isPicking() && !exit && linked.outputs() == 0) return warning(text("status.no_exit"), "");
        PowerState power = state.power();
        if (!power.module() && power.network() != NetworkState.READY) return warning(text("power." + power.network().name().toLowerCase(Locale.ROOT)), "");
        if (state.cost() > power.stored()) return warning(text("status.low"), text("status.needs", EnergyTransferKind.energy(state.cost())).getString());
        if (isPicking()) return new Status(text("status.picked", NodesPage.title(picked.node())).getString(), trips(state).getString(), mode().color(), ControllerMode.INPUT.coloredArrow());
        if (exit) return new Status(text(linked.inputs() == 1 ? "status.exit.one" : "status.exit", linked.inputs()).getString(), text("status.open").getString(), mode().color(), mode().coloredArrow());
        return new Status(text("status.entrance", linked.name()).getString(), trips(state).getString(), mode().color(), mode().coloredArrow());
    }

    private static Status warning(Component text, String right) {
        return new Status(text.getString(), right, Widgets.ERROR, Widgets.WARNING);
    }

    private static Component trips(PortalState state) {
        long trips = state.power().stored() / Math.max(1, state.cost());
        return text(trips == 1 ? "status.trips.one" : "status.trips", trips);
    }

    private void updateFooter(ChannelState channel) {
        if (channel.linked() == null || state == null) {
            detail.footer(text(channel.restricted() ? "status.private" : "footer.unlinked"), Widgets.MUTED, -1);
            return;
        }
        boolean exit = mode() == ControllerMode.OUTPUT && !isPicking();
        long now = minecraft == null || minecraft.level == null ? 0 : minecraft.level.getGameTime();
        Component last = state.lastTrip().<Component>map(trip -> text(trip.arrival() ? "footer.arrival" : "footer.trip", trip.traveler(), NetworkText.elapsed((int) Math.max(0, (now - trip.time()) / 20)))).orElse(text("footer.none"));
        Component right = exit ? text(state.today() == 1 ? "footer.today.one" : "footer.today", state.today()) : text("footer.cost", EnergyTransferKind.energy(state.cost()));
        detail.footer(last, Widgets.TEXT, state.cost() == 0 && !exit ? Component.empty() : right);
    }

    @Override
    protected void containerTick() {
        // The mode arrives apart from the list, and the time since the last trip keeps counting.
        if (minecraft != null && minecraft.level != null && minecraft.level.getGameTime() % 10 == 0) refresh();
    }

    private record Status(String text, String right, int color, @Nullable Sprite icon) {
    }

    /** The panel texture, the energy bar and the line about where the portal leads. */
    private final class Backdrop extends BaseComponent {
        private Backdrop() {
            sizing(Sizing.fixed(WIDTH), Sizing.fixed(HEIGHT));
            positioning(Positioning.absolute(0, 0));
        }

        @Override
        public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
            context.blit(BACKGROUND, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
            boolean named = state != null && !state.name().isEmpty();
            Widgets.text(context, Widgets.fit(named ? state.name() : title.getString(), 110), x + 8, y + 9, Widgets.TEXT);
            if (state != null) drawEnergy(context, state);
            int textX = x + 8;
            if (status.icon() != null) {
                Widgets.draw(context, status.icon(), textX, y + STATUS_Y);
                textX += status.icon().width() + 3;
            }
            PortalPeer to = status.icon() == null || status.color() == Widgets.ERROR ? null : leadsTo();
            if (to != null) {
                Widgets.swatch(context, to.color(), textX, y + STATUS_Y);
                textX += 11;
            }
            int rightWidth = Widgets.font().width(status.right());
            Widgets.text(context, Widgets.fit(status.text(), x + RIGHT - rightWidth - 6 - textX), textX, y + STATUS_Y, status.color());
            Widgets.textRight(context, status.right(), x + RIGHT, y + STATUS_Y, status.color() == Widgets.ERROR ? Widgets.ERROR : Widgets.MUTED);
            Widgets.text(context, text("allowed"), x + 8, y + 49, Widgets.MUTED);
        }

        private void drawEnergy(OwoUIDrawContext context, PortalState state) {
            PowerState power = state.power();
            boolean low = power.stored() < Math.max(1, state.cost());
            Widgets.draw(context, low ? Widgets.BOLT_LOW : Widgets.BOLT, x + 172, y + 10);
            int filled = (int) Math.round((double) Math.min(power.stored(), power.capacity()) / Math.max(1, power.capacity()) * Widgets.ENERGY_FILL.width());
            Widgets.drawPart(context, Widgets.ENERGY_FILL, x + BAR_X + 1, y + BAR_Y + 1, power.stored() > 0 ? Math.max(1, filled) : 0);
            String amount = EnergyTransferKind.energy(power.stored()).replace(" E", "") + " / " + EnergyTransferKind.energy(power.capacity());
            context.drawCenteredString(Widgets.font(), amount, x + BAR_X + BAR_WIDTH / 2, y + BAR_Y + 3, Widgets.WHITE);
        }

        @Override
        public void drawTooltip(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
            if (state == null || mouseX < x + BAR_X - 10 || mouseX >= x + BAR_X + BAR_WIDTH || mouseY < y + BAR_Y || mouseY >= y + BAR_Y + BAR_HEIGHT) return;
            PowerState power = state.power();
            List<Component> lines = new ArrayList<>();
            lines.add(text("energy"));
            lines.add(gray(Component.translatable("block.transpo.network_battery.tooltip.energy", EnergyTransferKind.energy(power.stored()), EnergyTransferKind.energy(power.capacity()))));
            if (state.cost() > 0) {
                lines.add(gray(text("footer.cost", EnergyTransferKind.energy(state.cost()))));
                long trips = power.stored() / state.cost();
                lines.add(gray(text(trips == 1 ? "energy.enough.one" : "energy.enough", trips)));
            }
            if (power.module()) lines.add(gray(text("energy.input", PortalEnergy.MAX_INPUT)));
            if (power.network() == NetworkState.READY) lines.add(power.networkName().isEmpty() ? gray(text("power.ready.private")) : gray(text("power.ready", power.networkName())));
            else if (power.network() != NetworkState.NONE) lines.add(text("power." + power.network().name().toLowerCase(Locale.ROOT)).copy().withStyle(ChatFormatting.RED));
            context.renderComponentTooltip(Widgets.font(), lines, mouseX, mouseY);
        }

        private static Component gray(Component text) {
            return text.copy().withStyle(ChatFormatting.GRAY);
        }
    }

    /** Players, both, or entities. */
    private final class AllowedToggle extends BaseComponent {
        private static final int FACE = 8;

        private AllowedToggle() {
            sizing(Sizing.fixed(3 * SEGMENT_STEP + 2), Sizing.fixed(16));
            positioning(Positioning.absolute(SEGMENT_X, SEGMENT_Y));
        }

        @Override
        public void draw(OwoUIDrawContext context, int mouseX, int mouseY, float partialTicks, float delta) {
            for (Allowed option : Allowed.values()) {
                int left = x + option.ordinal() * SEGMENT_STEP;
                boolean active = state != null && state.allowed() == option;
                if (active) Widgets.draw(context, Widgets.SEGMENT_ACTIVE, left, y);
                Component label = text("allowed." + option.id());
                int faces = option == Allowed.BOTH ? 2 : 1;
                int width = faces * (FACE + 1) + 1 + Widgets.font().width(label);
                int cursor = left + (SEGMENT_STEP + 2 - width) / 2;
                if (option != Allowed.ENTITIES) cursor = face(context, PLAYER_FACE, 64, cursor, active);
                if (option != Allowed.PLAYERS) cursor = face(context, PIG_FACE, 32, cursor, active);
                context.drawString(Widgets.font(), label, cursor + 1, y + 4, active ? Widgets.WHITE : Widgets.INACTIVE, true);
            }
        }

        private int face(OwoUIDrawContext context, ResourceLocation texture, int textureHeight, int x, boolean active) {
            if (!active) context.setColor(0.7F, 0.7F, 0.7F, 1);
            context.blit(texture, x, y + 4, 8, 8, FACE, FACE, 64, textureHeight);
            context.setColor(1, 1, 1, 1);
            return x + FACE + 1;
        }

        @Override
        public boolean onMouseDown(double mouseX, double mouseY, int button) {
            if (button != 0 || state == null) return false;
            Allowed option = Allowed.values()[Mth.clamp((int) mouseX / SEGMENT_STEP, 0, 2)];
            if (option == state.allowed()) return false;
            UISounds.playButtonSound();
            send(new SetAllowed(option));
            return true;
        }

        @Override
        public boolean canFocus(FocusSource source) {
            return source == FocusSource.MOUSE_CLICK;
        }
    }
}
