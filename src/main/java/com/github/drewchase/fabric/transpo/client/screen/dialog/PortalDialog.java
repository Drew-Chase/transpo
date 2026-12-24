package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.EntityPortalScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.NodesPage;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalAccess;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeer;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.network.PortalPackets.RenamePortal;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalColor;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalPublic;
import com.github.drewchase.fabric.transpo.network.PortalPackets.SetPortalTimes;
import com.github.drewchase.fabric.transpo.transfer.Network;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.component.TextBoxComponent;
import io.wispforest.owo.ui.core.OwoUIDrawContext;
import io.wispforest.owo.ui.core.Surface;
import io.wispforest.owo.ui.util.UISounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The color of a portal and who may change it. */
@Environment(EnvType.CLIENT)
public final class PortalDialog extends ControllerDialog {
    private static final int WIDTH = 224;
    private static final int NAME_X = 40;
    private static final int NAME_Y = 24;
    private static final int COLOR_Y = 57;
    private static final int COLOR_STEP = 13;
    private static final int COLOR_SIZE = 11;
    private static final int TOGGLE_Y = 111;
    private static final int STEP = 61;
    private static final int DELAY_Y = 165;
    private static final int COOLDOWN_Y = 185;
    private static final int VALUE_X = 158;
    private static final int VALUE_WIDTH = 40;

    private final EntityPortalScreen screen;
    private final TextBoxComponent name;
    private final ButtonComponent players;
    private final ButtonComponent automatic;

    public PortalDialog(EntityPortalScreen screen) {
        super(Surface.PANEL, WIDTH, 236, EntityPortalScreen.text("settings"));
        this.screen = screen;
        name = addTextBox(NAME_X, NAME_Y, WIDTH - LEFT - NAME_X, Network.MAX_NAME_LENGTH);
        name.text(screen.state() == null ? "" : screen.state().name());
        name.setHint(EntityPortalScreen.text("unnamed").copy().withStyle(ChatFormatting.DARK_GRAY));
        automatic = addButton(EntityPortalScreen.text("color.auto"), LEFT, 74, 208, 18, () -> screen.send(new SetPortalColor(Optional.empty())));
        players = addButton(NetworkText.of("dialog.players"), 136, TOGGLE_Y - 1, 80, 18, () -> {
            rename();
            screen.open(new MembersDialog(screen.memberActions()));
        });
        addButton(NetworkText.of("players.done"), 114, 210, 102, 20, this::submit);
        stepper(DELAY_Y, 1, 0);
        stepper(COOLDOWN_Y, 0, 1);
    }

    private void rename() {
        PortalState state = screen.state();
        if (state != null && !name.getValue().strip().equals(state.name())) screen.send(new RenamePortal(name.getValue()));
    }

    @Override
    public void submit() {
        rename();
        screen.closeDialog();
    }

    /** Buttons that change the seconds in a row. Holding shift takes bigger steps. */
    private void stepper(int y, int delay, int cooldown) {
        for (int direction : new int[]{-1, 1}) {
            addButton(Component.literal(direction < 0 ? "-" : "+"), direction < 0 ? VALUE_X - 18 : VALUE_X + VALUE_WIDTH, y, 18, 18, () -> {
                PortalState state = screen.state();
                int step = direction * (Screen.hasShiftDown() ? 5 : 1);
                if (state != null) screen.send(new SetPortalTimes(state.delay() + step * delay, state.cooldown() + step * cooldown));
            });
        }
    }

    private void drawTime(OwoUIDrawContext context, String key, int seconds, int row) {
        Widgets.text(context, EntityPortalScreen.text(key), x + LEFT, y + row + 5, Widgets.MUTED);
        Component value = seconds == 0 ? EntityPortalScreen.text("time.none") : EntityPortalScreen.text("time.seconds", seconds);
        Widgets.text(context, value.getString(), x + VALUE_X + (VALUE_WIDTH - Widgets.font().width(value)) / 2, y + row + 5, Widgets.TEXT);
    }

    /** A sunken square in the color of a portal. */
    public static void swatch(GuiGraphics context, DyeColor color, int x, int y, int size) {
        float[] parts = color.getTextureDiffuseColors();
        Widgets.inset(context, x, y, size, size, 0xFF000000 | (int) (parts[0] * 255) << 16 | (int) (parts[1] * 255) << 8 | (int) (parts[2] * 255));
    }

    @Override
    protected void drawContent(OwoUIDrawContext context, int mouseX, int mouseY) {
        PortalState state = screen.state();
        if (state == null) return;
        automatic.active(state.colorChosen());
        players.active(state.access().canEdit());
        Widgets.text(context, NetworkText.of("dialog.name"), x + LEFT, y + NAME_Y + 5, Widgets.MUTED);
        Widgets.text(context, EntityPortalScreen.text("color"), x + LEFT, y + 45, Widgets.MUTED);
        for (DyeColor color : DyeColor.values()) swatch(context, color, x + LEFT + color.ordinal() * COLOR_STEP, y + COLOR_Y, COLOR_SIZE);
        for (DyeColor color : DyeColor.values()) {
            int left = x + LEFT + color.ordinal() * COLOR_STEP + 4;
            if (screen.usedBy(color) != null) context.fill(left, y + COLOR_Y + 4, left + 3, y + COLOR_Y + 7, color == DyeColor.WHITE || color == DyeColor.YELLOW ? 0xFF404040 : 0xFFFFFFFF);
        }
        Widgets.draw(context, Widgets.SWATCH_SELECTED, x + LEFT + screen.color().ordinal() * COLOR_STEP - 2, y + COLOR_Y - 2);
        Widgets.text(context, NetworkText.of("dialog.access"), x + LEFT, y + 99, Widgets.MUTED);
        drawAccess(context, state.access());
        drawTime(context, "time.delay", state.delay(), DELAY_Y);
        drawTime(context, "time.cooldown", state.cooldown(), COOLDOWN_Y);
    }

    private void drawAccess(OwoUIDrawContext context, PortalAccess access) {
        context.fill(x + LEFT, y + TOGGLE_Y - 1, x + LEFT + 2 * STEP + 2, y + TOGGLE_Y + 17, 0xFF373737);
        context.fill(x + LEFT + 1, y + TOGGLE_Y, x + LEFT + 2 * STEP + 1, y + TOGGLE_Y + 16, Widgets.TRACK);
        Widgets.draw(context, Widgets.ACCESS_ACTIVE, x + LEFT + 1 + (access.isPublic() ? 0 : STEP), y + TOGGLE_Y);
        label(context, NetworkText.of("public"), 0, access.isPublic());
        label(context, NetworkText.of("private"), STEP, !access.isPublic());
        if (!access.canEdit()) context.fill(x + LEFT, y + TOGGLE_Y - 1, x + LEFT + 2 * STEP + 2, y + TOGGLE_Y + 17, 0x66000000);
        Component rule = EntityPortalScreen.text(access.isPublic() ? "access.public" : "access.private");
        int line = y + 133;
        for (FormattedCharSequence text : Widgets.font().split(access.owner().isEmpty() ? rule : EntityPortalScreen.text("access.owner", access.owner(), rule), WIDTH - 2 * LEFT)) {
            context.drawString(Widgets.font(), text, x + LEFT, line, Widgets.MUTED, false);
            line += 10;
        }
    }

    private void label(OwoUIDrawContext context, Component text, int offset, boolean active) {
        context.drawCenteredString(Widgets.font(), text, x + LEFT + 1 + offset + STEP / 2, y + TOGGLE_Y + 4, active ? Widgets.WHITE : Widgets.INACTIVE);
    }

    private static int colorAt(double mouseX, double mouseY) {
        if (!isInside(mouseX, mouseY, LEFT, COLOR_Y, COLOR_STEP * DyeColor.values().length, COLOR_SIZE)) return -1;
        int offset = (int) mouseX - LEFT;
        return offset % COLOR_STEP < COLOR_SIZE ? offset / COLOR_STEP : -1;
    }

    @Override
    protected List<Component> tooltipAt(int mouseX, int mouseY) {
        int color = colorAt(mouseX, mouseY);
        if (color < 0) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("color.minecraft." + DyeColor.byId(color).getName()));
        PortalPeer user = screen.usedBy(DyeColor.byId(color));
        if (user != null) lines.add(EntityPortalScreen.text("color.used", NodesPage.title(user.node())).copy().withStyle(ChatFormatting.GRAY));
        return lines;
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY) {
        PortalState state = screen.state();
        int color = colorAt(mouseX, mouseY);
        if (color >= 0) screen.send(new SetPortalColor(Optional.of(DyeColor.byId(color))));
        else if (state != null && state.access().canEdit() && isInside(mouseX, mouseY, LEFT, TOGGLE_Y, 2 * STEP, 16)) screen.send(new SetPortalPublic(mouseX < LEFT + STEP));
        else return false;
        UISounds.playButtonSound();
        return true;
    }
}
