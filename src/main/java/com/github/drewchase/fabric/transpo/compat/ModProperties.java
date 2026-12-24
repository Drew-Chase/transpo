package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
//? if <1.20 {
/*import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;
*///?}

/** Where the properties of our blocks begin. Before 1.20, part of them came from a material. */
public final class ModProperties {
    private ModProperties() {
    }

    public static BlockBehaviour.Properties block() {
        //? if >=1.20 {
        return BlockBehaviour.Properties.of();
        //?} else
        /*return of(PushReaction.NORMAL);*/
    }

    /** Pistons cannot move it. */
    public static BlockBehaviour.Properties immovable() {
        //? if >=1.20 {
        return BlockBehaviour.Properties.of().pushReaction(PushReaction.BLOCK);
        //?} else
        /*return of(PushReaction.BLOCK);*/
    }
    /** In our creative tab, which the search of older versions wants to know. */
    public static Item.Properties item() {
        return new Item.Properties()/*? if <1.19.3 {*//*.tab(com.github.drewchase.fabric.transpo.registry.TranspoRegistries.MAIN_TAB)*//*?}*/;
    }
    //? if <1.20 {

    /*private static BlockBehaviour.Properties of(PushReaction reaction) {
        return BlockBehaviour.Properties.of(new Material(MaterialColor.NONE, false, true, true, true, false, false, reaction));
    }
    *///?}
}
