package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.ItemTransferKind;
import com.github.drewchase.fabric.transpo.compat.SavedItems;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.ItemKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.List;

/** Items that 1.20.1 saved in our own data, read by this version. */
final class SavedItemTests extends TestRig {
    private static CompoundTag tag(String text) throws Exception {
        return TagParser./*? if >=1.21.5 {*//*parseCompoundFully*//*?} else {*/parseTag/*?}*/(text);
    }

    private static final BlockPos CHEST = new BlockPos(200, -55, 200);

    /** Leaves items that hold something in a chest, for later runs with the same or a newer version. */
    private static void fillChest() {
        w.setBlockAndUpdate(CHEST, Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest = (ChestBlockEntity) w.getBlockEntity(CHEST);
        CompoundTag fluid = new CompoundTag(), variant = new CompoundTag(), tank = new CompoundTag(), battery = new CompoundTag();
        variant.putString("fluid", "minecraft:lava");
        fluid.put("variant", variant);
        fluid.putLong("amount", 162_000);
        tank.put("Fluid", fluid);
        battery.putLong("Energy", 777_777);
        battery.putString("NodeName", "Cellar");
        chest.setItem(0, Game.holding(TranspoRegistries.TANKS.get(1), tank));
        chest.setItem(1, Game.holding(TranspoRegistries.PUMPS.get(2), tank));
        chest.setItem(2, Game.holding(TranspoRegistries.NETWORK_BATTERIES.get(3), battery));
        chest.setItem(3, SavedItems.load(mesh()));
    }

    static void checkChest() {
        ChestBlockEntity chest = (ChestBlockEntity) w.getBlockEntity(CHEST);
        if (chest == null) {
            check("chest is there", false, w.getBlockState(CHEST));
            return;
        }
        for (int i = 0; i < 2; i++) {
            CompoundTag fluid = Game.block(chest.getItem(i)).getCompound("Fluid");
            check("item in a chest keeps its fluid", fluid.getLong("amount") == 162_000 && fluid.getCompound("variant").getString("fluid").equals("minecraft:lava"), chest.getItem(i) + " " + Game.data(chest.getItem(i)));
        }
        CompoundTag battery = Game.block(chest.getItem(2));
        check("battery in a chest keeps its energy and name", battery.getLong("Energy") == 777_777 && battery.getString("NodeName").equals("Cellar"), battery);
        check("filter in a chest keeps its items", FilterMeshItem.items(chest.getItem(3)).size() == 2 && !FilterMeshItem.allows(chest.getItem(3)), Game.data(chest.getItem(3)));
    }

    private static CompoundTag mesh() {
        try {
            return tag("{id:\"transpo:filter_mesh\",Count:1b,tag:{Block:1b,Items:[\"minecraft:dirt\",\"minecraft:grass\"]}}");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Without its mod an item cannot be read. The world may be opened with the mod again, so the bus keeps it as it was. */
    private static void goneInBus() throws Exception {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.ITEM_TRANSFER_BUSES.get(2).defaultBlockState());
        TransferBusBlockEntity bus = TransferBusBlockEntity.at(w, pos);
        bus.load(tag("{Buffers:[{side:4b,resource:{item:\"nomod:nothing\"},amount:641L},{side:4b,resource:{item:\"minecraft:dirt\"},amount:3L}],Held:[{side:4b,resource:{item:\"nomod:other\"},amount:642L}]}"));
        eq("a bus reads what it knows", 3, bus.carrier().buffer(ItemTransferKind.INSTANCE, Direction.WEST).total());
        String saved = Game.save(bus).toString();
        check("a bus keeps waiting items of a missing mod", saved.contains("nomod:nothing") && saved.contains("641"), saved);
        check("and those on their way", saved.contains("nomod:other") && saved.contains("642"), saved);
        bus.load(Game.save(bus));
        check("also the second time", Game.save(bus).toString().contains("nomod:nothing"), "");
        w.removeBlock(pos, false);
    }

    static void build() throws Exception {
        fillChest();
        checkChest();
        ItemKey plain = ItemKey.load(tag("{item:\"minecraft:cobblestone\"}"));
        check("old plain item", plain.equals(ItemKey.of(Items.COBBLESTONE)), plain);
        ItemKey sword = ItemKey.load(tag("{item:\"minecraft:diamond_sword\",tag:{Damage:7,display:{Name:'{\"text\":\"Bob\"}'}}}"));
        ItemStack stack = sword.toStack(1);
        check("old damage and name", stack.getItem() == Items.DIAMOND_SWORD && stack.getDamageValue() == 7 && stack.getHoverName().getString().equals("Bob"), sword);
        check("saved again", ItemKey.load(sword.save()).equals(sword), sword.save());
        check("another item is not the same", !ItemKey.load(tag("{item:\"minecraft:diamond_sword\",tag:{Damage:8}}")).equals(sword), "");
        ItemKey gone = ItemKey.load(tag("{item:\"nomod:nothing\"}"));
        check("removed item is blank", gone.isBlank(), gone);
        goneInBus();
        // Renamed in 1.20.3.
        Item grass = SavedItems.item("minecraft:grass");
        check("renamed item", grass != Items.AIR && BuiltInRegistries.ITEM.getKey(grass).getPath().matches("(short_)?grass"), grass);
        check("renamed cargo", ItemKey.load(tag("{item:\"minecraft:grass\"}")).getItem() == grass, "");
        ItemStack mesh = SavedItems.load(mesh());
        check("old filter", mesh.getItem() == TranspoRegistries.FILTER_MESH && !FilterMeshItem.allows(mesh) && FilterMeshItem.items(mesh).equals(List.of(Items.DIRT, grass)), Game.data(mesh));
        check("filter saved again", FilterMeshItem.items(SavedItems.load(SavedItems.save(mesh))).size() == 2, "");
        ItemStack tank = SavedItems.load(tag("{id:\"transpo:fluid_tank_tier_2\",Count:1b,tag:{BlockEntityTag:{Fluid:{variant:{fluid:\"minecraft:lava\"},amount:162000L}}}}"));
        CompoundTag held = StackData.block(tank);
        check("old tank item keeps its fluid", held != null && held.getCompound("Fluid").getLong("amount") == 162_000, Game.data(tank));
    }
}
