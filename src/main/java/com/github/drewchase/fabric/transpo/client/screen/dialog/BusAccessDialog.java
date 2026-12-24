package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.TransferBusScreen;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.network.BusPackets.BusAccess;
import com.github.drewchase.fabric.transpo.network.BusPackets.SetBusPublic;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
public final class BusAccessDialog extends ControllerDialog {
    private static final int WIDTH = 224;
    private static final int TOGGLE_Y = 28;
    private static final int STEP = 61;

    private final TransferBusScreen screen;
    private final ButtonComponent players;

    public BusAccessDialog(TransferBusScreen screen) {
        super(Surface.PANEL, WIDTH, 108, Component.translatable("screen.transpo.transfer_bus.access"));
        this.screen = screen;
        players = addButton(NetworkText.of("dialog.players"), 136, TOGGLE_Y - 1, 80, 18, () -> screen.open(new MembersDialog(screen.memberActions())));
        addButton(NetworkText.of("players.done"), 114, 82, 102, 20, screen::closeDialog);
        update();
    }

    public void update() {
        players.active(screen.access().canEdit());
    }

    @Override
    protected void drawContent(Canvas context, int mouseX, int mouseY) {
        BusAccess access = screen.access();
        context.fill(x + LEFT, y + TOGGLE_Y - 1, x + LEFT + 2 * STEP + 2, y + TOGGLE_Y + 17, 0xFF373737);
        context.fill(x + LEFT + 1, y + TOGGLE_Y, x + LEFT + 2 * STEP + 1, y + TOGGLE_Y + 16, Widgets.TRACK);
        Widgets.draw(context, Widgets.ACCESS_ACTIVE, x + LEFT + 1 + (access.isPublic() ? 0 : STEP), y + TOGGLE_Y);
        label(context, NetworkText.of("public"), 0, access.isPublic());
        label(context, NetworkText.of("private"), STEP, !access.isPublic());
        if (!access.canEdit()) context.fill(x + LEFT, y + TOGGLE_Y - 1, x + LEFT + 2 * STEP + 2, y + TOGGLE_Y + 17, 0x66000000);
        int line = y + 52;
        for (FormattedCharSequence text : Widgets.font().split(description(access), WIDTH - 2 * LEFT)) {
            context.drawString(Widgets.font(), text, x + LEFT, line, Widgets.MUTED, false);
            line += 10;
        }
    }

    private void label(Canvas context, Component text, int offset, boolean active) {
        context.drawCenteredString(Widgets.font(), text, x + LEFT + 1 + offset + STEP / 2, y + TOGGLE_Y + 4, active ? Widgets.WHITE : Widgets.INACTIVE);
    }

    private static Component description(BusAccess access) {
        String key = "screen.transpo.transfer_bus.access.";
        if (!access.network().isEmpty()) return Component.translatable(key + "inherited", access.network());
        Component rule = Component.translatable(key + (access.isPublic() ? "public" : "private"));
        return access.owner().isEmpty() ? rule : Component.translatable(key + "owner", access.owner(), rule);
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        if (!screen.access().canEdit() || !isInside(mouseX, mouseY, LEFT, TOGGLE_Y, 2 * STEP, 16)) return false;
        UISounds.playButtonSound();
        screen.send(new SetBusPublic(mouseX < LEFT + STEP));
        return true;
    }
}
