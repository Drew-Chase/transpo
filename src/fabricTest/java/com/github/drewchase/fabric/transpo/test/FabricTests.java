package com.github.drewchase.fabric.transpo.test;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;

public final class FabricTests implements ModInitializer, ClientModInitializer {
    @Override
    public void onInitialize() {
        new TestServer().start();
    }

    @Override
    public void onInitializeClient() {
        new TestClient().start();
    }
}
