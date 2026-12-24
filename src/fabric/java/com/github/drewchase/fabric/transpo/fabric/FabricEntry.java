package com.github.drewchase.fabric.transpo.fabric;

import com.github.drewchase.fabric.transpo.common.Builds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;

/** Where Fabric starts the mod. */
public final class FabricEntry implements ModInitializer, ClientModInitializer {
    @Override
    public void onInitialize() {
        Builds.current().start(null);
    }

    @Override
    public void onInitializeClient() {
        Builds.current().startClient();
    }
}
