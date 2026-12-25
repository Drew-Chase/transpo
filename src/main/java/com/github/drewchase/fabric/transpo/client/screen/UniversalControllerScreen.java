package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Insets;
import com.github.drewchase.fabric.transpo.client.ui.LabelComponent;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.StackLayout;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.LinkNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.UnlinkNetwork;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One list for every type on the left. A block shows its three channels on the right, a handheld the selected network. */
@ClientOnly
public class UniversalControllerScreen extends NetworkScreen<NetworkControllerMenu> {
    private static final ResourceLocation BACKGROUND = Transpo.id("textures/gui/universal_controller.png");
    private static final int WIDTH = 340;
    private static final int HEIGHT = 206;
    private static final int RIGHT = 332;
    private static final int CARD_X = 214;
    private static final int CARD_Y = 42;
    private static final int CARD_STEP = 49;
    private static final int CARD_WIDTH = 118;
    private static final int CARD_HEIGHT = 46;
    private static final int PANEL_COLOR = 0xFFC6C6C6;

    private final List<Card> cards = new ArrayList<>();
    private final List<OrderButton> orders = new ArrayList<>();
    private StackLayout panel;
    private FlowLayout emptyState;
    private NetworkListComponent list;
    private NetworkDetailComponent detail;
    private ButtonComponent editButton;
    private @Nullable TransferType filter;
    private String search = "";
    private String status = "";
    private String footer = "";

    public UniversalControllerScreen(NetworkControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    public TransferType defaultType() {
        return filter == null ? types().get(0) : filter;
    }

    @Override
    protected void buildPanel(StackLayout panel) {
        this.panel = panel;
        panel.child(new Backdrop());
        buildFilters();
        panel.child(new SearchBox(104, 27, 82, NetworkText.of("search.short"), value -> {
            search = value.strip();
            list.search(value);
            refresh();
        }));
        panel.child(button(Component.literal("+"), 188, 27, 20, 18, this::create));

        list = NetworkListComponent.byType(this::pick, this::prompts).onEdit(this::edit);
        emptyState = emptyState();
        detail = new NetworkDetailComponent(13, -2);
        if (menu.handheld()) {
            panel.child(1, detail);
            editButton = button(NetworkText.of("edit"), 218, 164, 107, 20, () -> edit(selected));
            panel.child(editButton);
        } else {
            for (int i = 0; i < types().size(); i++) buildChannel(types().get(i), CARD_Y + CARD_STEP * i);
        }
        refresh();
    }

    private void buildFilters() {
        int x = 8;
        for (int i = -1; i < types().size(); i++) {
            TransferType type = i < 0 ? null : types().get(i);
            int width = type == null ? 24 : 20;
            ButtonComponent button = button(type == null ? NetworkText.of("filter.all") : Component.empty(), x, 27, width, 18, () -> {
                filter = type;
                list.only(type);
                refresh();
            });
            button.renderer((context, component) -> {
                ButtonComponent.Renderer.VANILLA.draw(context, component);
                if (type != null) context.item(NetworkText.icon(type), component.x() + 2, component.y() + 1);
                if (filter == type) context.outline(component.x() - 1, component.y() - 1, component.width() + 2, component.height() + 2, 0xFFFFFFFF);
            });
            if (type != null) button.tooltip(NetworkText.name(type));
            panel.child(button);
            x += width + 3;
        }
    }

    private void buildChannel(TransferType type, int y) {
        Card card = new Card(type, y);
        cards.add(card);
        panel.child(card);
        ButtonComponent button = button(Component.empty(), CARD_X + 98, y + 24, 18, 18, () -> {
        });
        orders.add(new OrderButton(button, order -> send(type, order)));
        panel.child(button);
    }

    private static ButtonComponent button(Component text, int x, int y, int width, int height, Runnable onPress) {
        ButtonComponent button = Components.button(text, pressed -> onPress.run());
        button.sizing(Sizing.fixed(width), Sizing.fixed(height)).positioning(Positioning.absolute(x, y));
        return button;
    }

    private FlowLayout emptyState() {
        FlowLayout state = Containers.verticalFlow(Sizing.fixed(200), Sizing.fixed(130));
        state.horizontalAlignment(HorizontalAlignment.CENTER).positioning(Positioning.absolute(8, 49));
        state.gap(6).padding(Insets.top(26));
        state.child(Components.item(NetworkText.icon(TransferType.ITEM)));
        state.child(Components.label(NetworkText.of("empty.scrollarea.title")).shadow(true));
        LabelComponent hint = Components.label(NetworkText.of("empty.universal"));
        state.child(hint.color(Widgets.LIGHT).shadow(true).maxWidth(140).horizontalTextAlignment(HorizontalAlignment.CENTER));
        ButtonComponent create = Components.button(NetworkText.of("empty.scrollarea.cta"), pressed -> create());
        create.sizing(Sizing.fixed(90), Sizing.fixed(18));
        return state.child(create);
    }

    private void pick(UUID id) {
        NetworkEntry network = networks.get(id);
        if (network == null) return;
        select(id);
        if (!menu.handheld() && !isLinked(network) && !channel(network.type()).restricted()) send(new LinkNetwork(id));
    }

    private List<Component> prompts(NetworkEntry network) {
        List<Component> prompts = new ArrayList<>();
        ChannelState channel = channel(network.type());
        if (menu.handheld()) prompts.add(NetworkText.of("tooltip.prompt"));
        else if (!isLinked(network) && !channel.restricted()) {
            prompts.add(NetworkText.of("tooltip.link", NetworkText.name(network.type())));
            if (channel.linked() != null) prompts.add(NetworkText.of("tooltip.replaces", channel.linked().name()).copy().withStyle(ChatFormatting.GRAY));
        }
        if (network.canEdit()) prompts.add(NetworkText.of("tooltip.edit"));
        return prompts;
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
        list.rates(rates, batteries);
        list.select(selected);
        for (TransferType type : types()) list.mode(type, menu.getMode(type));
        NetworkEntry network = selected == null ? null : networks.get(selected);
        if (menu.handheld()) {
            detail.show(network, null, network == null ? 0 : rates.getOrDefault(selected, 0F), ControllerMode.INPUT, network == null ? null : batteries.get(selected));
            detail.footer(Component.empty(), Widgets.MUTED, -1);
            editButton.active(network != null && network.canEdit());
            status = NetworkText.count(networks.size()).getString();
        } else {
            long linked = types().stream().filter(type -> channel(type).linked() != null).count();
            status = NetworkText.of("channels.linked", linked, types().size()).getString();
            for (int i = 0; i < orders.size(); i++) orders.get(i).active(!channel(types().get(i)).restricted());
        }
        footer = Widgets.fit(footer().getString(), WIDTH - 16);
    }

    private Component footer() {
        if (!search.isEmpty()) return NetworkText.of("footer.matches", list.shown(), search);
        if (menu.handheld()) return NetworkText.of("handheld.desc.universal");
        List<String> moving = new ArrayList<>();
        boolean any = false;
        for (TransferType type : types()) {
            NetworkEntry linked = channel(type).linked();
            if (linked == null) continue;
            any = true;
            if (rates.getOrDefault(linked.id(), 0F) > 0) moving.add(NetworkText.rate(type, rates.get(linked.id())));
        }
        if (!any) return NetworkText.of("channels.none");
        return moving.isEmpty() ? NetworkText.of("channels.idle") : NetworkText.of("channels.moving", String.join(", ", moving));
    }

    @Override
    protected void containerTick() {
        if (menu.handheld()) return;
        for (int i = 0; i < types().size(); i++) {
            orders.get(i).select(menu.getOrder(types().get(i)));
            list.mode(types().get(i), menu.getMode(types().get(i)));
        }
    }

    /** The panel texture and the text that belongs to no component. */
    private final class Backdrop extends BaseComponent {
        private Backdrop() {
            sizing(Sizing.fixed(WIDTH), Sizing.fixed(HEIGHT));
            positioning(Positioning.absolute(0, 0));
        }

        @Override
        public void draw(Canvas context, int mouseX, int mouseY) {
            context.blit(BACKGROUND, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
            Widgets.text(context, title, x + 8, y + 9, Widgets.TEXT);
            Widgets.textRight(context, status, x + RIGHT, y + 9, Widgets.MUTED);
            if (menu.handheld()) context.fill(x + CARD_X, y + CARD_Y, x + RIGHT, y + CARD_Y + 2 * CARD_STEP + CARD_HEIGHT, PANEL_COLOR);
            else Widgets.text(context, NetworkText.of("channels"), x + CARD_X, y + 31, Widgets.MUTED);
            Widgets.text(context, footer, x + 8, y + 193, Widgets.MUTED);
        }
    }

    /** One channel: what it is linked to, how much it moves, and which way. */
    private final class Card extends BaseComponent {
        private static final int TOGGLE_X = 4;
        private static final int TOGGLE_Y = 26;
        private static final int TOGGLE_STEP = 24;
        private static final int TOGGLE_WIDTH = 26;
        private static final int TOGGLE_HEIGHT = 14;
        private static final int TEXT_X = 22;

        private final TransferType type;

        private Card(TransferType type, int y) {
            this.type = type;
            sizing(Sizing.fixed(CARD_WIDTH), Sizing.fixed(CARD_HEIGHT));
            positioning(Positioning.absolute(CARD_X, y));
        }

        @Override
        public void draw(Canvas context, int mouseX, int mouseY) {
            ChannelState channel = channel(type);
            NetworkEntry linked = channel.linked();
            ControllerMode mode = menu.getMode(type);
            context.item(NetworkText.icon(type), x + 3, y + 4);
            Widgets.text(context, NetworkText.name(type), x + TEXT_X, y + 3, Widgets.TEXT);
            String name = linked != null ? linked.name() : NetworkText.of(channel.restricted() ? "private" : "not_linked").getString();
            NetworkRate battery = linked == null ? null : batteries.get(linked.id());
            String stored = battery == null ? "" : EnergyTransferKind.energy(battery.stored());
            Widgets.text(context, Widgets.fit(name, CARD_WIDTH - TEXT_X - 4 - (stored.isEmpty() ? 0 : Widgets.font().width(stored) + 4)), x + TEXT_X, y + 12, linked != null ? mode.color() : Widgets.MUTED);
            Widgets.textRight(context, stored, x + CARD_WIDTH - 4, y + 12, Widgets.MUTED);
            segment(context, ControllerMode.INPUT, mode, linked != null || !channel.restricted());
            segment(context, ControllerMode.OUTPUT, mode, linked != null || !channel.restricted());
            if (linked == null) return;
            Widgets.textRight(context, NetworkText.rate(type, rates.getOrDefault(linked.id(), 0F)), x + CARD_WIDTH - 4, y + 3, Widgets.MUTED);
            if (battery != null) Widgets.energyBar(context, x + 58, y + 29, 36, 8, battery.stored(), battery.capacity());
            else if (channel.seconds() >= 0) Widgets.text(context, NetworkText.of("ago", NetworkText.elapsed(channel.seconds())), x + 58, y + 29, Widgets.MUTED);
        }

        private void segment(Canvas context, ControllerMode side, ControllerMode mode, boolean active) {
            int left = x + TOGGLE_X + side.ordinal() * TOGGLE_STEP;
            if (side == mode) Widgets.draw(context, side == ControllerMode.INPUT ? Widgets.SMALL_INPUT : Widgets.SMALL_OUTPUT, left, y + TOGGLE_Y);
            Component label = NetworkText.of(side == ControllerMode.INPUT ? "in" : "out");
            context.drawString(Widgets.font(), label, left + (TOGGLE_WIDTH - Widgets.font().width(label) + 1) / 2, y + TOGGLE_Y + 3, side == mode ? Widgets.WHITE : Widgets.INACTIVE, true);
            if (!active) context.fill(left, y + TOGGLE_Y, left + TOGGLE_WIDTH, y + TOGGLE_Y + TOGGLE_HEIGHT, 0x66000000);
        }

        @Override
        public boolean onMouseDown(double mouseX, double mouseY, int button) {
            ChannelState channel = channel(type);
            if (channel.restricted()) return false;
            boolean toggle = mouseX >= TOGGLE_X && mouseX < TOGGLE_X + TOGGLE_STEP + TOGGLE_WIDTH && mouseY >= TOGGLE_Y && mouseY < TOGGLE_Y + TOGGLE_HEIGHT;
            if (button == InputConstants.MOUSE_BUTTON_LEFT && toggle) send(type, mouseX < TOGGLE_X + TOGGLE_STEP ? ControllerMode.INPUT : ControllerMode.OUTPUT);
            else if (button == InputConstants.MOUSE_BUTTON_LEFT && channel.linked() != null) select(channel.linked().id());
            else if (button == InputConstants.MOUSE_BUTTON_RIGHT && channel.linked() != null) send(new UnlinkNetwork(type));
            else return false;
            UISounds.playButtonSound();
            return true;
        }

        @Override
        public boolean canFocus() {
            return true;
        }

        @Override
        public void drawTooltip(Canvas context, int mouseX, int mouseY) {
            if (!isInBoundingBox(mouseX, mouseY)) return;
            ChannelState channel = channel(type);
            NetworkEntry linked = channel.linked();
            List<Component> lines = new ArrayList<>();
            lines.add(NetworkText.of("channel.title", NetworkText.name(type)));
            if (linked == null) {
                lines.add(NetworkText.of(channel.restricted() ? "footer.private" : "channel.link").copy().withStyle(ChatFormatting.GRAY));
            } else {
                boolean input = menu.getMode(type) == ControllerMode.INPUT;
                lines.add(NetworkText.of(input ? "channel.input" : "channel.output", linked.name()).copy().withStyle(input ? ChatFormatting.BLUE : ChatFormatting.GOLD));
                lines.add(NetworkText.of("tooltip.rate", NetworkText.rate(type, rates.getOrDefault(linked.id(), 0F))).copy().withStyle(ChatFormatting.GRAY));
                NetworkRate battery = batteries.get(linked.id());
                if (battery != null) lines.add(NetworkText.stored(battery));
                lines.add(NetworkText.of("channel.unlink").copy().withStyle(ChatFormatting.YELLOW));
            }
            context.tooltip(Widgets.font(), lines, mouseX, mouseY);
        }
    }
}
