package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.client.screen.ItemNetworkControllerScreen;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.AddMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RemoveMember;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.RequestMembers;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.UUID;

@Environment(EnvType.CLIENT)
record NetworkMemberActions(ItemNetworkControllerScreen screen, UUID list) implements MemberActions {
    @Override
    public boolean editable() {
        return screen.canEdit(list);
    }

    @Override
    public void request() {
        screen.send(new RequestMembers(list));
    }

    @Override
    public void add(String name) {
        screen.send(new AddMember(list, name));
    }

    @Override
    public void remove(UUID player) {
        screen.send(new RemoveMember(list, player));
    }

    @Override
    public void close() {
        screen.closeDialog();
    }
}
