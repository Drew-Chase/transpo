package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;
public class EnergyTests extends TestRig {
    static final long BIG = 1_000_000_000_000L;
    static final long[] RATE = {256, 2048, 16384, 131072};
    static void build() {
        for (int tier = 1; tier <= 4; tier++) { int k = tier; BlockPos p = next(); var a = cell(w, p, BIG, BIG, false, true); var b = cell(w, p.east(4), 0, BIG, true, false);
            line(w, p.east(), cable(k), cable(k), cable(k)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(3), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[1]; at(20, () -> s[0] = b.amount); at(120, () -> { eq("tier " + k + " rate", RATE[k - 1] * 100, b.amount - s[0]); eq("tier " + k + " conserved", BIG, a.amount + b.amount);
                check("tier " + k + " holds nothing", !(w.getBlockEntity(p.east()) instanceof com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity bus) || bus.held(bus.kind()).isEmpty(), ""); }); }
        { BlockPos p = next(); var a = cell(w, p, BIG, BIG, false, true); var b = cell(w, p.east(4), 0, BIG, true, false);
            line(w, p.east(), cable(4), cable(1), cable(4)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(3), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[1]; at(20, () -> s[0] = b.amount); at(120, () -> { eq("mixed capped at slowest", 25600, b.amount - s[0]); w.destroyBlock(p.east(2), false); s[0] = b.amount; });
            at(160, () -> { eq("cut stops flow", s[0], b.amount); eq("cut conserves", BIG, a.amount + b.amount); line(w, p.east(2), cable(4)); }); at(200, () -> check("repair resumes", b.amount > s[0], b.amount - s[0])); }
        { BlockPos p = next(); var a = cell(w, p, BIG, BIG, false, true); var b = cell(w, p.east(3), 0, BIG, true, false); var c = cell(w, p.east(2).south(2), 0, BIG, true, false);
            line(w, p.east(), cable(4), cable(4)); w.setBlockAndUpdate(p.east(2).south(), cable(1).defaultBlockState()); mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(2), Direction.EAST, FaceMode.PUSH); mode(w, p.east(2).south(), Direction.SOUTH, FaceMode.PUSH);
            at(120, () -> { check("mixed outputs both fed", b.amount > 0 && c.amount > 0, b.amount + " / " + c.amount); eq("mixed outputs conserved", BIG, a.amount + b.amount + c.amount); }); }
        { BlockPos p = next(); var a = cell(w, p, BIG, BIG, false, true); var b = cell(w, p.east(2), 0, 1000, true, false);
            line(w, p.east(), cable(1)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(), Direction.EAST, FaceMode.PUSH); int[] low = {1000};
            for (int i = 40; i < 200; i++) at(i, () -> { low[0] = (int) Math.min(low[0], b.amount); b.amount -= 100; }); at(200, () -> check("small buffer never starves at 100 E/t", low[0] >= 100, "lowest " + low[0])); }
        { BlockPos p = next(), q = new BlockPos(8, 200, 8); nether.setChunkForced(0, 0, true); var a = cell(w, p, BIG, BIG, false, true); var b = cell(nether, q.east(2), 0, BIG, true, false); Network n = net(TransferType.ENERGY);
            line(w, p.east(), cable(2)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(2), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, n);
            controller(nether, q, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.OUTPUT, n); line(nether, q.east(), cable(2)); mode(nether, q.east(), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[1]; at(20, () -> s[0] = b.amount); at(120, () -> { eq("cross-dimension rate", 204800, b.amount - s[0]); eq("cross-dimension conserved", BIG, a.amount + b.amount);
                near("network rate E/t", 2048, com.github.drewchase.fabric.transpo.persistence.TransferHistory.get(server).rate(TransferHistory.get(server).moved(n.getId())) / 20, 110); }); }
        for (int k = 1; k <= 4; k += 3) { int tier = k; BlockPos p = next(); w.setBlockAndUpdate(p, Blocks.CHEST.defaultBlockState()); w.setBlockAndUpdate(p.east(4), Blocks.CHEST.defaultBlockState());
            ((ChestBlockEntity) w.getBlockEntity(p)).setItem(0, new ItemStack(Items.IRON_INGOT, 16)); Block bus = TransferBusBlock.of(ItemTransferKind.INSTANCE, BusTier.byOrdinal(tier - 1)); line(w, p.east(), bus, bus, bus);
            mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(3), Direction.EAST, FaceMode.PUSH); int[] first = {-1}; for (int i = 0; i < 150; i++) { int now = i; at(i, () -> { if (first[0] < 0 && !((ChestBlockEntity) w.getBlockEntity(p.east(4))).isEmpty()) first[0] = now; }); }
            at(150, () -> near("item hold unchanged tier " + tier, tier == 1 ? 61 : 4, first[0], 3)); at(215, () -> eq("items all arrive tier " + tier, 16, ((ChestBlockEntity) w.getBlockEntity(p.east(4))).countItem(Items.IRON_INGOT))); }
        { BlockPos p = next(); w.setBlockAndUpdate(p, TranspoRegistries.TANKS.get(0).defaultBlockState()); w.setBlockAndUpdate(p.east(4), TranspoRegistries.TANKS.get(1).defaultBlockState()); Block bus = TransferBusBlock.of(FluidTransferKind.INSTANCE, BusTier.TIER_1); line(w, p.east(), bus, bus, bus);
            var water = net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant.of(net.minecraft.world.level.material.Fluids.WATER); long B = 81000;
            var S = net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.SIDED;
            at(1, () -> { try (var tx = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) { S.find(w, p, Direction.UP).insert(water, 5 * B, tx); tx.commit(); } mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(3), Direction.EAST, FaceMode.PUSH); });
            at(200, () -> eq("fluid arrives", 5 * B, S.find(w, p.east(4), Direction.UP).iterator().next().getAmount())); }
        { BlockPos p = next(); Block gen = block("techreborn:solid_fuel_generator"), furnace = block("techreborn:electric_furnace"), store = block("techreborn:low_voltage_su");
            for (Block b : new Block[]{gen, furnace, store}) System.out.println("RIG block " + b); w.setBlockAndUpdate(p, gen.defaultBlockState()); w.setBlockAndUpdate(p.east(2), furnace.defaultBlockState()); w.setBlockAndUpdate(p.east().south(), store.defaultBlockState());
            line(w, p.east(), cable(1)); cable(1).setPlacedBy(w, p.east(), w.getBlockState(p.east()), player, new ItemStack(cable(1))); BusSystem sys = BusSystem.get(server);
            check("auto side generator", sys.mode(w, p.east(), Direction.WEST) == FaceMode.PULL, sys.mode(w, p.east(), Direction.WEST)); check("auto side machine", sys.mode(w, p.east(), Direction.EAST) == FaceMode.PUSH, sys.mode(w, p.east(), Direction.EAST)); check("auto side storage output face", sys.mode(w, p.east(), Direction.SOUTH) == FaceMode.PULL, sys.mode(w, p.east(), Direction.SOUTH));
            for (Direction d : Direction.values()) for (BlockPos q : new BlockPos[]{p, p.east(2)}) { EnergyStorage s = EnergyStorage.SIDED.find(w, q, d); System.out.println("RIG info " + w.getBlockState(q).getBlock() + " " + d + " " + (s == null ? null : s.supportsInsertion() + "/" + s.supportsExtraction())); }
            ((net.minecraft.world.Container) w.getBlockEntity(p)).setItem(0, new ItemStack(Items.COAL, 8)); at(200, () -> { EnergyStorage s = EnergyStorage.SIDED.find(w, p.east(2), Direction.WEST); check("TR generator powers TR furnace", s != null && s.getAmount() > 0, s == null ? "none" : s.getAmount()); }); }
    }
    static Block block(String id) { return BuiltInRegistries.BLOCK.get(new ResourceLocation(id)); }
}
