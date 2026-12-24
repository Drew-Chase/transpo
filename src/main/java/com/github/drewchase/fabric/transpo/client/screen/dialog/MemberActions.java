package com.github.drewchase.fabric.transpo.client.screen.dialog;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import java.util.UUID;

@ClientOnly
public interface MemberActions {
    UUID list();

    boolean editable();

    void request();

    void add(String name);

    void remove(UUID player);

    void close();
}
