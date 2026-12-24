package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.Transpo;
//? if neoforge && >=1.20.3
/*import com.github.drewchase.fabric.transpo.storage.StorageLookups;*/
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
//? if !neoforge
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(Transpo.MOD_ID)
public final class ForgeMod {
    //? if neoforge {
    /*public ForgeMod(IEventBus bus) {
    *///?} else {
    public ForgeMod(/*? if >=26.4 {*//*FMLJavaModLoadingContext context*//*?}*/) {
        IEventBus bus = /*? if >=26.4 {*//*context*//*?} else {*/FMLJavaModLoadingContext.get()/*?}*/.getModEventBus();
    //?}
        Registrar.listen(bus);
        //? if neoforge && >=1.20.3
        /*StorageLookups.listen(bus);*/
        //? if neoforge && >=1.20.4
        /*PacketTransport.listen(bus);*/
        if (FMLEnvironment./*? if neoforge && >=1.21.9 {*//*getDist()*//*?} else {*/dist/*?}*/ == Dist.CLIENT) ClientSetup.listen(bus);
    }
}
