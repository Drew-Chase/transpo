package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.item.*;
import com.github.drewchase.fabric.transpo.menu.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import java.util.*;
public class ToolTests extends TestRig {
    static VoidGeneratorBlockEntity gen(BlockPos p) { w.setBlockAndUpdate(p, TranspoRegistries.VOID_GENERATOR.defaultBlockState()); return (VoidGeneratorBlockEntity) w.getBlockEntity(p); }
    static Block bus(TransferKind<?> k, int t) { return TransferBusBlock.of(k, BusTier.byOrdinal(t - 1)); }
    static InteractionResult wrench(Player who, BlockPos p, Direction face, boolean sneak) { who.setShiftKeyDown(sneak); ItemStack s = new ItemStack(TranspoRegistries.WRENCH); who.setItemInHand(InteractionHand.MAIN_HAND, s);
        var hit = new BlockHitResult(Vec3.atCenterOf(p).relative(face, 0.125), face, p, false); InteractionResult r = sneak ? InteractionResult.PASS : w.getBlockState(p).use(w, who, InteractionHand.MAIN_HAND, hit);
        if (r == InteractionResult.PASS) r = s.useOn(new UseOnContext(w, who, InteractionHand.MAIN_HAND, s, hit)); who.setShiftKeyDown(false); return r; }
    static ItemStack take(Player who, Item i) { for (int k = 0; k < who.getInventory().getContainerSize(); k++) { var s = who.getInventory().getItem(k); if (s.is(i)) { var c = s.copy(); who.getInventory().setItem(k, ItemStack.EMPTY); return c; } } return ItemStack.EMPTY; }
    static void chest(BlockPos p, int n) { w.setBlockAndUpdate(p, Blocks.CHEST.defaultBlockState()); var c = (ChestBlockEntity) w.getBlockEntity(p); for (int i = 0; n > 0; i++) { int k = Math.min(64, n); c.setItem(i, new ItemStack(Items.COBBLESTONE, k)); n -= k; } }
    static void build() {
        { BlockPos p = next(); var g = gen(p); w.setBlockAndUpdate(p.above(), Blocks.HOPPER.defaultBlockState()); ((HopperBlockEntity) w.getBlockEntity(p.above())).setItem(0, new ItemStack(Items.DIRT, 10)); at(150, () -> { eq("hopper: 10 items make 10 E", 10, g.energyAmount()); check("hopper empty", ((HopperBlockEntity) w.getBlockEntity(p.above())).isEmpty(), ""); }); }
        { BlockPos p = next(); chest(p, 300); w.setBlockAndUpdate(p.east(), bus(ItemTransferKind.INSTANCE, 4).defaultBlockState()); mode(w, p.east(), Direction.WEST, FaceMode.PULL); var g = gen(p.east(2)); mode(w, p.east(), Direction.EAST, FaceMode.PUSH); at(300, () -> { eq("bus: 300 items make 300 E", 300, g.energyAmount()); }); }
        { BlockPos p = next(); var g = gen(p); var c = cell(w, p.east(4), 0, 1L << 40, true, false); line(w, p.east(), cable(1), cable(1), cable(1)); for (int i = 1; i < 4; i++) ((Block) cable(1)).setPlacedBy(w, p.east(i), w.getBlockState(p.east(i)), player, new ItemStack(cable(1)));
            check("cable pulls from generator by itself", BusSystem.get(server).mode(w, p.east(), Direction.WEST) == FaceMode.PULL, ""); check("cable pushes into machine", BusSystem.get(server).mode(w, p.east(3), Direction.EAST) == FaceMode.PUSH, "");
            var m = new VoidGeneratorMenu(1, player.getInventory(), g); m.getSlot(0).set(new ItemStack(Items.STICK, 64)); m.broadcastChanges(); eq("slot feeds", 64, g.energyAmount()); at(20, () -> eq("power arrives through cable", 64, c.amount)); }
        { BlockPos p = next(); var g = gen(p); try (var t = Transaction.openOuter()) { eq("full buffer takes only what fits", 10_000, g.items(null).insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.DIRT), 12_345, t)); t.commit(); }
            try (var t = Transaction.openOuter()) { eq("full refuses", 0, g.items(null).insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.DIRT), 1, t)); } var m = new VoidGeneratorMenu(1, player.getInventory(), g); m.getSlot(0).set(new ItemStack(Items.STICK, 5)); m.broadcastChanges(); eq("slot keeps what does not fit", 5, m.getSlot(0).getItem().getCount());
            try (var t = Transaction.openOuter()) { eq("nothing can fill it with power", 0, g.energy(null).insert(10, t)); } player.getInventory().clearContent(); wrench(player, p, Direction.UP, true); var s = take(player, TranspoRegistries.VOID_GENERATOR.asItem()); eq("picked up generator keeps energy", 10_000, BlockItem.getBlockEntityData(s).getLong("Energy")); RecipeTests.place(s, p); eq("placed generator holds energy", 10_000, ((VoidGeneratorBlockEntity) w.getBlockEntity(p)).energyAmount());
            var c = cell(w, p.east(), 0, 1L << 40, true, false); at(10, () -> eq("pushes into a machine beside it", 10_000, c.amount)); }
        for (var k : new TransferKind[]{ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE}) { BlockPos p = next(); String n = k.type().id(); w.setBlockAndUpdate(p, bus(k, 2).defaultBlockState()); BlockPos q = p.north();
            if (n.equals("item")) chest(q, 1); else if (n.equals("fluid")) w.setBlockAndUpdate(q, TranspoRegistries.TANKS.get(0).defaultBlockState()); else cell(w, q, 0, 10, true, true); w.setBlockAndUpdate(p, Block.updateFromNeighbourShapes(w.getBlockState(p), w, p));
            var sys = BusSystem.get(server); String seen = ""; for (int i = 0; i < 4; i++) { var r = wrench(player, p, Direction.NORTH, false); check(n + " wrench used, no screen", r.consumesAction() && player.containerMenu == player.inventoryMenu, r); seen += sys.mode(w, p, Direction.NORTH) + " "; } check(n + " wrench cycles", seen.equals("PULL PUSH IGNORE PULL "), seen);
            wrench(player, p, Direction.UP, false); check(n + " other face means the only storage", sys.mode(w, p, Direction.NORTH) == FaceMode.PUSH, sys.mode(w, p, Direction.NORTH)); check(n + " link shown", w.getBlockState(p).getValue(TransferBusBlock.side(Direction.NORTH)) == BusLink.END && TransferBusBlock.end(w, p, Direction.NORTH) == FaceMode.PUSH, w.getBlockState(p));
            sys.claim(w, p, player); sys.editAccess(w, p, player, a -> a.withPublic(false)); var other = FakePlayer.get(w, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "other")); check(n + " stranger refused", wrench(other, p, Direction.NORTH, false) == InteractionResult.FAIL && sys.mode(w, p, Direction.NORTH) == FaceMode.PUSH, ""); check(n + " stranger cannot pick up", wrench(other, p, Direction.NORTH, true) == InteractionResult.FAIL && !w.getBlockState(p).isAir(), "");
            player.getInventory().clearContent(); wrench(player, p, Direction.NORTH, true); var s = take(player, bus(k, 2).asItem()); check(n + " bus picked up plain", w.getBlockState(p).isAir() && s.getCount() == 1 && !s.hasTag(), s + " " + s.getTag()); }
        { BlockPos p = next(); gen(p.east()); w.setBlockAndUpdate(p, cable(1).defaultBlockState()); wrench(player, p, Direction.EAST, false); wrench(player, p, Direction.EAST, false); check("skips what the neighbor lacks", BusSystem.get(server).mode(w, p, Direction.EAST) == FaceMode.IGNORE, BusSystem.get(server).mode(w, p, Direction.EAST)); }
        { BlockPos p = next(); var nw = net(TransferType.ENERGY); BatteryTests.bat(p, 3, 5_000_000, nw); player.getInventory().clearContent(); wrench(player, p, Direction.UP, true); var s = take(player, TranspoRegistries.NETWORK_BATTERIES.get(2).asItem()); eq("battery item energy", 5_000_000, BlockItem.getBlockEntityData(s).getLong("Energy")); eq("pool empty", 0, BatteryTests.pool(nw)); RecipeTests.place(s, p); eq("battery back in network", 5_000_000, BatteryTests.pool(nw)); }
        { BlockPos p = next(); var nw = net(TransferType.ITEM); var b = TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK; controller(w, p, b, ControllerMode.OUTPUT, nw); ((NetworkControllerBlockEntity) w.getBlockEntity(p)).setOrder(TransferType.ITEM, TransferOrder.RANDOM); player.getInventory().clearContent(); wrench(player, p, Direction.UP, true); check("unlinked while held", ((Object) ControllerIndex.get(server).controllers(nw.getId())).toString().equals("[]"), ""); var s = take(player, b.asItem()); RecipeTests.place(s, p); var be = (NetworkControllerBlockEntity) w.getBlockEntity(p); check("controller keeps link, mode, order", nw == be.getNetwork(TransferType.ITEM) && be.getOrder(TransferType.ITEM) == TransferOrder.RANDOM && w.getBlockState(p).getValue(NetworkControllerBlock.MODE) == ControllerMode.OUTPUT, be.getOrder(TransferType.ITEM) + " " + w.getBlockState(p)); }
        { BlockPos p = next(); CompoundTag be = new CompoundTag(), f = new CompoundTag(); f.put("variant", FluidVariant.of(Fluids.LAVA).toNbt()); f.putLong("amount", 2 * 81000); be.put("Fluid", f); be.putLong("Energy", 321); RecipeTests.place(RecipeTests.with(TranspoRegistries.PUMPS.get(1), be), p); player.getInventory().clearContent(); wrench(player, p, Direction.UP, true); var s = take(player, TranspoRegistries.PUMPS.get(1).asItem()); check("pump keeps fluid and energy", be.equals(BlockItem.getBlockEntityData(s)), s.getTag());
            RecipeTests.place(RecipeTests.with(TranspoRegistries.TANKS.get(1), be), p.east(3)); wrench(player, p.east(3), Direction.UP, true); s = take(player, TranspoRegistries.TANKS.get(1).asItem()); eq("tank keeps fluid", 2 * 81000, BlockItem.getBlockEntityData(s).getCompound("Fluid").getLong("amount")); w.setBlockAndUpdate(p.east(5), Blocks.STONE.defaultBlockState()); check("vanilla blocks are left alone", wrench(player, p.east(5), Direction.UP, true) == InteractionResult.PASS && !w.getBlockState(p.east(5)).isAir(), ""); }
        player.getInventory().clearContent();
    }
}
