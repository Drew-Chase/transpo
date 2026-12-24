package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import team.reborn.energy.api.EnergyStorage;
public class PumpTests extends TestRig {
    static final long B = 81000;
    static PumpBlockEntity pump(BlockPos p, int tier) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, -1, 2))) w.setBlockAndUpdate(q, (q.getY() == p.getY() - 1 && Math.abs(q.getX() - p.getX()) < 2 && Math.abs(q.getZ() - p.getZ()) < 2 ? Blocks.WATER : Blocks.STONE).defaultBlockState());
        w.setBlockAndUpdate(p, TranspoRegistries.PUMPS.get(tier - 1).defaultBlockState()); return (PumpBlockEntity) w.getBlockEntity(p); }
    static long give(BlockPos p, long e) { try (Transaction t = Transaction.openOuter()) { long n = EnergyStorage.SIDED.find(w, p, Direction.UP).insert(e, t); t.commit(); return n; } }
    static void build() {
        { BlockPos p = next(); var u = pump(p, 2); at(80, () -> { eq("unpowered pump holds nothing", 0, u.amount()); check("unpowered status", u.status() == PumpBlockEntity.Status.NO_POWER, u.status()); eq("accepts 1000 E", 1000, give(p, 1000)); });
            at(180, () -> { eq("1000 E pumps 10 buckets", 10 * B, u.amount()); eq("energy spent", 0, u.energyAmount()); }); }
        { BlockPos p = next(); var u = pump(p, 1); give(p, 5000); eq("tier 1 energy cap", 1000, u.energyAmount()); at(150, () -> { eq("tier 1 tank fills to 4", 4 * B, u.amount()); eq("full tank costs nothing", 600, u.energyAmount()); check("full status", u.status() == PumpBlockEntity.Status.FULL, u.status());
            var copy = (PumpBlockEntity) BlockEntity.loadStatic(p, w.getBlockState(p), u.saveWithFullMetadata()); eq("energy survives save", 600, copy.energyAmount()); eq("fluid survives save", 4 * B, copy.amount());
            check("nozzle takes no energy", EnergyStorage.SIDED.find(w, p, Direction.DOWN) == null, ""); check("energy is insert only", !EnergyStorage.SIDED.find(w, p, Direction.UP).supportsExtraction(), ""); }); }
        { BlockPos p = next(); w.setBlockAndUpdate(p, TranspoRegistries.PUMPS.get(1).defaultBlockState()); var u = (PumpBlockEntity) w.getBlockEntity(p); give(p, 500); at(100, () -> { check("dry pump idle", u.status() == PumpBlockEntity.Status.IDLE, u.status()); eq("dry pump spends nothing", 500, u.energyAmount()); }); }
        for (int k = 1; k <= 4; k++) { int tier = k; BlockPos p = k < 3 ? next() : new BlockPos(k * 400 + 8, -55, 8); w.setChunkForced(p.getX() >> 4, 0, true); var u = pump(p, tier); var a = cell(w, p.east(2), 1_000_000, 1_000_000, false, true); w.setBlockAndUpdate(p.above(), Blocks.AIR.defaultBlockState());
            w.setBlockAndUpdate(p.east(), cable(tier).defaultBlockState()); cable(tier).setPlacedBy(w, p.east(), w.getBlockState(p.east()), player, ItemStack.EMPTY);
            var sys = BusSystem.get(server); check("cable powers pump side t" + tier, sys.mode(w, p.east(), Direction.WEST) == FaceMode.PUSH && sys.mode(w, p.east(), Direction.EAST) == FaceMode.PULL, "");
            at(150, () -> { long used = 1_000_000 - a.amount - u.energyAmount(); check("cable-fed pump t" + tier + " works", u.amount() > 0, u.amount() / B + " B"); eq("cost 100 E per bucket t" + tier, u.amount() / B * 100, used); }); }
        { BlockPos p = next(); w.setBlockAndUpdate(p.east(), cable(1).defaultBlockState()); BusSystem.get(server).claim(w, p.east(), player); pump(p, 1); TranspoRegistries.PUMPS.get(0).setPlacedBy(w, p, w.getBlockState(p), player, ItemStack.EMPTY); check("pump placed second connects", BusSystem.get(server).mode(w, p.east(), Direction.WEST) == FaceMode.PUSH, ""); }
    }
}
