package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.ScrollBar;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.AddMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberAdded;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMembers;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RemoveMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestMembers;
import com.github.drewchase.fabric.transpo.transfer.Network;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class MembersDialog extends ControllerDialog {
    private static final int VISIBLE_ROWS = 5;
    private static final int ROW_HEIGHT = 18;
    private static final int LIST_Y = 49;
    private static final int LIST_WIDTH = 198;
    private static final int LIST_HEIGHT = VISIBLE_ROWS * ROW_HEIGHT;
    private static final int TRACK_X = 208;
    private static final int REMOVE_X = LEFT + LIST_WIDTH - ROW_HEIGHT;

    private final NetworkEntry network;
    private final ScrollBar scroll = new ScrollBar(Widgets.SCROLL_THUMB_WIDE, Widgets.SCROLL_THUMB_WIDE, LIST_HEIGHT, VISIBLE_ROWS);
    private final Component empty = NetworkText.of("players.empty");
    private final TextBoxComponent name;
    private final ButtonComponent add;
    private List<NetworkMember> members = List.of();
    private String count = "";
    private String status = "";
    private int statusColor = Widgets.MUTED;
    private boolean waiting;

    MembersDialog(ItemNetworkControllerScreen screen, NetworkEntry network) {
        super(screen, Surface.PANEL, 224, 184, NetworkText.of("players.title"));
        this.network = network;
        name = addTextBox(LEFT, 26, 152, 16);
        name.setHint(NetworkText.of("players.hint").copy().withStyle(style -> style.withColor(0x808080)));
        add = addButton(NetworkText.of("players.add"), 163, 26, 53, 18, this::submit);
        addButton(NetworkText.of("players.done"), 114, 158, 102, 20, screen::closeDialog);
        name.onChanged().subscribe(value -> updateAdd());
        updateAdd();
        scroll.content(0);
    }

    private void updateAdd() {
        add.active(!waiting && !name.getValue().isBlank());
    }

    private void setStatus(Component status, int color) {
        this.status = Widgets.fit(status.getString(), 208);
        statusColor = color;
    }

    public void show(NetworkMembers packet) {
        if (!packet.network().equals(network.id())) return;
        members = packet.members();
        count = members.size() + " / " + Network.MAX_MEMBERS;
        scroll.content(members.size());
    }

    public void show(MemberAdded packet) {
        if (!packet.network().equals(network.id())) return;
        waiting = false;
        boolean added = packet.result() == MemberResult.ADDED;
        setStatus(NetworkText.of("players.result." + packet.result().name().toLowerCase(Locale.ROOT), packet.name()), added ? Widgets.MUTED : Widgets.ERROR);
        if (added && name.getValue().strip().equalsIgnoreCase(packet.name())) name.text("");
        updateAdd();
    }

    @Override
    public void opened() {
        focus(name);
        screen.send(new RequestMembers(network.id()));
    }

    @Override
    public boolean isStale() {
        return !screen.canEdit(network.id());
    }

    @Override
    public void submit() {
        if (waiting || name.getValue().isBlank()) return;
        waiting = true;
        setStatus(NetworkText.of("players.searching"), Widgets.MUTED);
        updateAdd();
        screen.send(new AddMember(network.id(), name.getValue().strip()));
    }

    @Override
    protected void drawContent(OwoUIDrawContext context, int mouseX, int mouseY) {
        Widgets.textRight(context, count, x + 216, y + 9, Widgets.MUTED);
        context.fill(x + LEFT, y + 20, x + 216, y + 21, 0xFF8B8B8B);
        context.fill(x + LEFT, y + 21, x + 216, y + 22, 0xFFFFFFFF);
        drawInset(context, x + LEFT, y + LIST_Y - 1, LIST_WIDTH, LIST_HEIGHT + 2);
        context.fill(x + TRACK_X, y + LIST_Y, x + TRACK_X + 8, y + LIST_Y + LIST_HEIGHT, Widgets.TRACK);
        scroll.draw(context, x + TRACK_X, y + LIST_Y);
        Widgets.text(context, status, x + LEFT, y + 144, statusColor);
        if (members.isEmpty()) context.drawCenteredString(Widgets.font(), empty, x + LEFT + LIST_WIDTH / 2, y + LIST_Y + 40, Widgets.LIGHT);

        int hovered = removeAt(mouseX, mouseY);
        int end = Math.min(members.size(), scroll.offset() + VISIBLE_ROWS);
        for (int i = scroll.offset(); i < end; i++) {
            int rowY = y + LIST_Y + (i - scroll.offset()) * ROW_HEIGHT;
            context.fill(x + LEFT + 1, rowY, x + LEFT + LIST_WIDTH - 1, rowY + ROW_HEIGHT - 1, 0xFFC6C6C6);
            Widgets.text(context, members.get(i).name(), x + LEFT + 5, rowY + 5, Widgets.TEXT);
            if (i == hovered) context.fill(x + REMOVE_X, rowY, x + LEFT + LIST_WIDTH - 1, rowY + ROW_HEIGHT - 1, 0xFFE6E6E6);
            Widgets.draw(context, Widgets.CROSS, x + REMOVE_X + 6, rowY + 6);
        }
    }

    private static void drawInset(OwoUIDrawContext context, int x, int y, int width, int height) {
        context.fill(x, y, x + width, y + height, 0xFFFFFFFF);
        context.fill(x, y, x + width - 1, y + height - 1, 0xFF373737);
        context.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF8B8B8B);
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        int member = removeAt(mouseX, mouseY);
        return member < 0 ? List.of() : List.of(NetworkText.of("players.remove", members.get(member).name()));
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        if (isInside(mouseX, mouseY, TRACK_X, LIST_Y, 8, LIST_HEIGHT)) {
            scroll.grab(mouseY - LIST_Y);
            return true;
        }
        int member = removeAt(mouseX, mouseY);
        if (member < 0) return false;
        UISounds.playButtonSound();
        screen.send(new RemoveMember(network.id(), members.get(member).id()));
        return true;
    }

    @Override
    public boolean onMouseDrag(double mouseX, double mouseY, double deltaX, double deltaY, int button) {
        return scroll.drag(mouseY - LIST_Y);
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

    private int removeAt(double mouseX, double mouseY) {
        if (!isInside(mouseX, mouseY, REMOVE_X, LIST_Y, ROW_HEIGHT - 1, LIST_HEIGHT)) return -1;
        int member = ((int) mouseY - LIST_Y) / ROW_HEIGHT + scroll.offset();
        return member < members.size() ? member : -1;
    }
}
