package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.NetworkScreen;
import com.github.drewchase.fabric.transpo.client.screen.NetworkText;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.DeleteNetwork;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class DeleteDialog extends ControllerDialog {
    private final NetworkScreen<?> screen;
    private final NetworkEntry network;
    private final List<FormattedCharSequence> warning;

    DeleteDialog(NetworkScreen<?> screen, NetworkEntry network) {
        super(Surface.PANEL, 200, 82, NetworkText.of("dialog.delete.title", network.name()));
        this.screen = screen;
        this.network = network;
        warning = Widgets.font().split(NetworkText.of(network.type() == TransferType.ENTITY ? "dialog.delete.warning.entity" : "dialog.delete.warning", network.inputs() + network.outputs()), 184);
        addButton(NetworkText.of("cancel"), LEFT, 54, 90, 20, screen::closeDialog);
        addButton(NetworkText.of("dialog.delete"), 102, 54, 90, 20, () -> screen.send(new DeleteNetwork(network.id())));
    }

    @Override
    public boolean isStale() {
        return !screen.canEdit(network.id());
    }

    @Override
    protected void drawContent(Canvas context, int mouseX, int mouseY) {
        for (int i = 0; i < warning.size(); i++) {
            context.drawString(Widgets.font(), warning.get(i), x + LEFT, y + 25 + 10 * i, Widgets.MUTED, false);
        }
    }
}
