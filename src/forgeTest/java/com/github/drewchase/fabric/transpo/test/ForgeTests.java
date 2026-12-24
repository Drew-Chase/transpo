package com.github.drewchase.fabric.transpo.test;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
//? if !neoforge
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("transpo_test")
public final class ForgeTests {
    //? if neoforge {
    /*public ForgeTests(IEventBus bus) {
    *///?} else {
    public ForgeTests(/*? if >=26.4 {*//*FMLJavaModLoadingContext context*//*?}*/) {
        IEventBus bus = /*? if >=26.4 {*//*context*//*?} else {*/FMLJavaModLoadingContext.get()/*?}*/.getModEventBus();
    //?}
        // Late, so the checks run after the mod in each tick, as they do on Fabric.
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            new TestServer().start();
            if (FMLEnvironment./*? if neoforge && >=1.21.9 {*//*getDist()*//*?} else {*/dist/*?}*/ == Dist.CLIENT) Client.start();
        }));
    }

    /** In a class of its own, because a dedicated server has none of these classes. */
    private static final class Client {
        private static void start() {
            new TestClient().start();
        }
    }
}
