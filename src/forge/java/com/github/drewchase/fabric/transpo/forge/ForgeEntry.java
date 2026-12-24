package com.github.drewchase.fabric.transpo.forge;
//? if forge {

import com.github.drewchase.fabric.transpo.common.Builds;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Where Forge starts the mod. */
@Mod("transpo")
public final class ForgeEntry {
    /** Used up to 26.3. */
    public ForgeEntry() {
        Builds.current().start(null);
    }

    /** Forge prefers this one if it knows it, and has no other way to the context since 26.4. */
    public ForgeEntry(FMLJavaModLoadingContext context) {
        Builds.current().start(context);
    }
}
//?}
