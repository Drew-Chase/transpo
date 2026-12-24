package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.menu.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.material.Fluids;
import java.util.*;
public class UniversalControllerTests extends TestRig {
    static final UniversalControllerBlock U = (UniversalControllerBlock) TranspoRegistries.UNIVERSAL_CONTROLLER;
    static NetworkControllerBlockEntity uni(BlockPos p, ControllerMode i, ControllerMode f, ControllerMode e, Network... n) { var s = U.withMode(U.withMode(U.withMode(U.defaultBlockState(), TransferType.ITEM, i), TransferType.FLUID, f), TransferType.ENERGY, e); w.setBlockAndUpdate(p, s); for (var x : n) ControllerBlock.link(w, p, x, player); return (NetworkControllerBlockEntity) w.getBlockEntity(p); }
    static int count(BlockPos p) { int n = 0; var c = (ChestBlockEntity) w.getBlockEntity(p); for (int i = 0; i < 27; i++) n += c.getItem(i).getCount(); return n; }
    static TankBlockEntity tank(BlockPos p, long amount) { w.setBlockAndUpdate(p, TranspoRegistries.TANKS.get(2).defaultBlockState()); var t = (TankBlockEntity) w.getBlockEntity(p); if (amount > 0) try (var x = Transaction.openOuter()) { t.group().insert(FluidVariant.of(Fluids.WATER), amount, x); x.commit(); } return t; }
    static Network[] nets() { return new Network[]{net(TransferType.ITEM), net(TransferType.FLUID), net(TransferType.ENERGY)}; }
    static void build() {
        { BlockPos p = next(), q = p.east(8); var n = nets(); var I = ControllerMode.INPUT; var O = ControllerMode.OUTPUT;
            ToolTests.chest(p.west(2), 200); var tank = tank(p.north(2), 10 * 81000); var cell = cell(w, q.north(2), 5000, 1 << 20, false, true);
            ToolTests.chest(q.west(2), 0); var out = tank(q.south(2), 0); var sink = cell(w, p.south(2), 0, 1 << 20, true, false);
            uni(p, I, I, O, n); uni(q, O, O, I, n);
            BlockPos[] at = {p.west(), p.north(), q.north(), q.west(), q.south(), p.south()}; TransferKind<?>[] k = {ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE, ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE}; Direction[] d = {Direction.WEST, Direction.NORTH, Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.SOUTH};
            for (int i = 0; i < 6; i++) { w.setBlockAndUpdate(at[i], ToolTests.bus(k[i], 4).defaultBlockState()); mode(w, at[i], d[i], i < 3 ? FaceMode.PULL : FaceMode.PUSH); w.setBlockAndUpdate(at[i], Block.updateFromNeighbourShapes(w.getBlockState(at[i]), w, at[i])); check("universal link " + i, w.getBlockState(at[i]).getValue(TransferBusBlock.side(d[i].getOpposite())) == BusLink.END && TransferBusBlock.end(w, at[i], d[i].getOpposite()) == (i < 3 ? FaceMode.PUSH : FaceMode.PULL), w.getBlockState(at[i])); }
            at(200, () -> { eq("three at once: items", 200, count(q.west(2))); eq("three at once: fluid", 10 * 81000, out.amount()); eq("three at once: fluid gone", 0, tank.amount()); eq("three at once: energy", 5000, sink.amount); eq("energy gone", 0, cell.amount); });
            at(210, () -> { ControllerIndex.get(server).unlink(Port.of(w, p, TransferType.FLUID)); check("unlinking one keeps others", ControllerIndex.get(server).get(Port.of(w, p, TransferType.ITEM)) != null && ControllerIndex.get(server).get(Port.of(w, p, TransferType.ENERGY)) != null, ""); ToolTests.chest(p.west(2), 64); tank.group(); try (var x = Transaction.openOuter()) { tank.group().insert(FluidVariant.of(Fluids.WATER), 81000, x); x.commit(); } });
            at(330, () -> { eq("items still flow", 264, count(q.west(2))); eq("fluid stopped", 81000, tank.amount()); }); }
        { BlockPos p = next(); var n = nets(); var be = uni(p, ControllerMode.OUTPUT, ControllerMode.INPUT, ControllerMode.OUTPUT, n); be.setOrder(TransferType.FLUID, TransferOrder.RANDOM); be.setOrder(TransferType.ENERGY, TransferOrder.FILL_FIRST);
            var menu = new NetworkControllerMenu(1, be, U.types(), 0, x -> true); menu.clickMenuButton(player, NetworkControllerMenu.button(TransferType.ITEM, ControllerMode.INPUT)); check("menu sets one mode", U.mode(w.getBlockState(p), TransferType.ITEM) == ControllerMode.INPUT && U.mode(w.getBlockState(p), TransferType.ENERGY) == ControllerMode.OUTPUT && ControllerIndex.get(server).get(Port.of(w, p, TransferType.ITEM)).mode() == ControllerMode.INPUT, w.getBlockState(p));
            menu.clickMenuButton(player, NetworkControllerMenu.button(TransferType.ITEM, TransferOrder.NEAREST_FIRST)); check("menu sets one order", be.getOrder(TransferType.ITEM) == TransferOrder.NEAREST_FIRST && be.getOrder(TransferType.FLUID) == TransferOrder.RANDOM, ""); check("bad buttons refused", !menu.clickMenuButton(player, 99) && !menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, 7), "");
            player.getInventory().clearContent(); ToolTests.wrench(player, p, Direction.UP, true); var s = ToolTests.take(player, U.asItem()); check("held universal is unlinked", ControllerIndex.get(server).controllers(n[0].getId()).isEmpty(), s.getTag()); RecipeTests.place(s, p); be = (NetworkControllerBlockEntity) w.getBlockEntity(p);
            check("universal keeps everything", be.getNetwork(TransferType.ITEM) == n[0] && be.getNetwork(TransferType.FLUID) == n[1] && be.getNetwork(TransferType.ENERGY) == n[2] && be.getOrder(TransferType.ENERGY) == TransferOrder.FILL_FIRST && be.getOrder(TransferType.FLUID) == TransferOrder.RANDOM && U.mode(w.getBlockState(p), TransferType.ENERGY) == ControllerMode.OUTPUT && U.mode(w.getBlockState(p), TransferType.FLUID) == ControllerMode.INPUT, w.getBlockState(p));
            var other = FakePlayer.get(w, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "other")); check("public: stranger controls", menuOf(p).controls(TransferType.FLUID, other), ""); n[1].set(n[1].getName(), Items.REDSTONE, DyeColor.RED, false); check("private: channel locked, others free", !menuOf(p).controls(TransferType.FLUID, other) && menuOf(p).controls(TransferType.ITEM, other), ""); check("private: cannot break", !net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(w, other, p, w.getBlockState(p), w.getBlockEntity(p)), ""); check("owner can break", net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(w, player, p, w.getBlockState(p), w.getBlockEntity(p)), "");
            check("item bus beside it is free", BusSystem.mayConnect(w, p.east(), TransferType.ITEM, other), ""); check("fluid bus beside it is refused", !BusSystem.mayConnect(w, p.east(), TransferType.FLUID, other), ""); }
    }
    static NetworkControllerMenu menuOf(BlockPos p) { return new NetworkControllerMenu(1, (NetworkControllerBlockEntity) w.getBlockEntity(p), U.types(), 0, x -> true); }
}
