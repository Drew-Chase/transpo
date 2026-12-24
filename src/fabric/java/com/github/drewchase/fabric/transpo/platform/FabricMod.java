package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.api.ModInitializer;

public final class FabricMod implements ModInitializer {
    @Override
    public void onInitialize() {
        TranspoRegistries.register();
    }
}
