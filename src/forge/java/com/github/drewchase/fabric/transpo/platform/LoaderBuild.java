package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.common.Build;
//? if neoforge && >=1.20.3
/*import com.github.drewchase.fabric.transpo.storage.StorageLookups;*/
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
//? if !neoforge
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

public final class LoaderBuild implements Build {
    @Override
    public void start(@Nullable Object context) {
        //? if neoforge {
        /*IEventBus bus = (IEventBus) context;
        *///?} elif >=26.4 {
        /*IEventBus bus = ((FMLJavaModLoadingContext) context).getModEventBus();
        *///?} else
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Registrar.listen(bus);
        //? if neoforge && >=1.20.3
        /*StorageLookups.listen(bus);*/
        //? if neoforge && >=1.20.4
        /*PacketTransport.listen(bus);*/
        if (FMLEnvironment./*? if neoforge && >=1.21.9 {*//*getDist()*//*?} else {*/dist/*?}*/ == Dist.CLIENT) {
            ClientSetup.listen(bus);
            ClientSetup.addConfigButton(context);
        }
    }

    @Override
    public Object configScreen(Object parent) {
        return ClientSetup.configScreen(parent);
    }
}
