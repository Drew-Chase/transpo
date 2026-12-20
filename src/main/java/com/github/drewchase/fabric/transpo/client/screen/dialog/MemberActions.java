package com.github.drewchase.fabric.transpo.client.screen.dialog;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.UUID;

@Environment(EnvType.CLIENT)
public interface MemberActions {
    UUID list();

    boolean editable();

    void request();

    void add(String name);

    void remove(UUID player);

    void close();
}
