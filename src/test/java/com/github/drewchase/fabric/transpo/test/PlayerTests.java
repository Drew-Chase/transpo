package com.github.drewchase.fabric.transpo.test;

//? if =1.20.1 {
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;

import java.io.File;
//?}

/**
 * The player that a singleplayer world keeps in its level file. From 26.1 on, Minecraft updates that player before its
 * registries are complete, and does not start if that fails. A dedicated server never saves one, so the world of 1.20.1
 * gets it here.
 */
final class PlayerTests extends TestRig {
    /** As in singleplayer, the player also has a file of their own. */
    private static final String ID = "8c6c68bb-2bef-4a88-a644-dae54c10a447";

    private PlayerTests() {
    }

    static void save() throws Exception {
        //? if =1.20.1 {
        CompoundTag player = TagParser.parseTag("{DataVersion:3465,UUID:[I;-1939052357,737102472,-1505436955,1276159047],Pos:[0d,-55d,0d],Rotation:[0f,0f],Dimension:\"minecraft:overworld\",Health:20f,"
                + "Inventory:[{Slot:0b,id:\"transpo:fluid_tank_tier_2\",Count:1b,tag:{BlockEntityTag:{Fluid:{variant:{fluid:\"minecraft:lava\"},amount:162000L}}}},"
                + "{Slot:1b,id:\"transpo:universal_controller\",Count:1b},{Slot:2b,id:\"transpo:item_transfer_bus_tier_4\",Count:6b}]}");
        // The server writes the file last thing before it ends.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                File file = new File("world/level.dat");
                CompoundTag level = NbtIo.readCompressed(file);
                level.getCompound("Data").put("Player", player);
                NbtIo.writeCompressed(level, file);
                NbtIo.writeCompressed(player, new File("world/playerdata/" + ID + ".dat"));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }));
        //?}
    }
}
