package com.github.drewchase.fabric.transpo.compat;

//? if >=1.21.2 {
/*import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
*///?}
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
//? if <1.20 {
/*import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;
*///?}

/**
 * Where the properties of our blocks and items begin. Since 1.21.2 they know their ID, and before 1.20 part of those of a
 * block came from a material.
 */
public final class ModProperties {
    private ModProperties() {
    }

    public static BlockBehaviour.Properties block(String id) {
        return of(id, PushReaction./*? if >=26.3 {*//*PUSH_PULL*//*?} else {*/NORMAL/*?}*/);
    }

    /** Pistons cannot move it. */
    public static BlockBehaviour.Properties immovable(String id) {
        return of(id, PushReaction./*? if >=26.3 {*//*IMMOVEABLE*//*?} else {*/BLOCK/*?}*/);
    }

    private static BlockBehaviour.Properties of(String id, PushReaction reaction) {
        //? if >=1.21.2 {
        /*return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, Transpo.id(id))).pushReaction(reaction);
        *///?} elif >=1.20 {
        return BlockBehaviour.Properties.of().pushReaction(reaction);
        //?} else
        /*return BlockBehaviour.Properties.of(new Material(MaterialColor.NONE, false, true, true, true, false, false, reaction));*/
    }

    /** In our creative tab, which the search of older versions wants to know. */
    public static Item.Properties item(String id) {
        //? if >=1.21.2 {
        /*return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, Transpo.id(id)));
        *///?} else {
        return new Item.Properties()/*? if <1.19.3 {*//*.tab(com.github.drewchase.fabric.transpo.registry.TranspoRegistries.MAIN_TAB)*//*?}*/;
        //?}
    }

    /** The item of a block, which shares its name. */
    public static Item.Properties blockItem(String id) {
        return item(id)/*? if >=1.21.2 {*//*.useBlockDescriptionPrefix()*//*?}*/;
    }
}
