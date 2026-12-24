package com.github.drewchase.fabric.transpo.test;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("transpo_test")
public final class ForgeTests {
    public ForgeTests() {
        // Late, so the checks run after the mod in each tick, as they do on Fabric.
        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            new TestServer().start();
            if (FMLEnvironment.dist == Dist.CLIENT) Client.start();
        }));
    }

    /** In a class of its own, because a dedicated server has none of these classes. */
    private static final class Client {
        private static void start() {
            new TestClient().start();
        }
    }
}
