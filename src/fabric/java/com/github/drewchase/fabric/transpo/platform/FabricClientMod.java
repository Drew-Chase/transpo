package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.TranspoClient;
import net.fabricmc.api.ClientModInitializer;

@ClientOnly
public final class FabricClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        TranspoClient.start();
    }
}
