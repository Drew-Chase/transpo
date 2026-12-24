package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import java.util.UUID;
public class BatteryTests extends TestRig {
    static final long BIG = 1_000_000_000_000L; static final Block CTL = TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK;
    static BatteryIndex ix() { return BatteryIndex.get(server); }
    static GlobalPos k(BlockPos p) { return ControllerIndex.key(w, p); }
    static BlockPos bat(BlockPos p, int tier, long energy, Network n) { w.setBlockAndUpdate(p, TranspoRegistries.NETWORK_BATTERIES.get(tier - 1).defaultBlockState()); ix().fill(k(p), energy); if (n != null) ((NetworkBatteryBlockEntity) w.getBlockEntity(p)).link(n, player); return p; }
    static long pool(Network n) { var p = ix().pool(n.getId()); return p == null ? 0 : p.getAmount(); }
    static void build() {
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var a = cell(w, p, BIG, BIG, false, true); line(w, p.east(), cable(2)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(2), CTL, ControllerMode.INPUT, n);
            long[] s = new long[1]; at(20, () -> { eq("no battery, nothing leaves", BIG, a.amount); bat(p.south(3), 1, 0, n); }); at(40, () -> s[0] = pool(n)); at(90, () -> { eq("charge at cable rate", 2048 * 50, pool(n) - s[0]); eq("charge conserved", BIG, a.amount + pool(n)); near("charging is not a delivery", 0, TransferHistory.get(server).rate(TransferHistory.get(server).moved(n.getId())), 0); });
            at(215, () -> check("charge level shown", w.getBlockState(p.south(3)).getValue(NetworkBatteryBlock.CHARGE) == 2, w.getBlockState(p.south(3)) + " " + pool(n))); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var a = cell(w, p, BIG, BIG, false, true); var c = cell(w, p.east(6), 0, 1000, true, false); bat(p.south(3), 1, 0, n);
            line(w, p.east(), cable(1)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(2), CTL, ControllerMode.INPUT, n); controller(w, p.east(4), CTL, ControllerMode.OUTPUT, n); line(w, p.east(5), cable(1)); mode(w, p.east(5), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[3]; s[2] = 1000; at(30, () -> { s[0] = pool(n); s[1] = a.amount; }); for (int i = 31; i <= 130; i++) at(i, () -> { s[2] = Math.min(s[2], c.amount); c.amount -= 100; });
            at(131, () -> { near("battery takes only surplus", 15600, pool(n) - s[0], 400); check("consumer first", s[2] >= 700, s[2]); a.amount = 0; s[2] = 1000; }); for (int i = 132; i <= 200; i++) at(i, () -> { s[2] = Math.min(s[2], c.amount); c.amount -= 100; }); at(201, () -> check("battery takes over when source stops", s[2] >= 100, s[2])); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var c = cell(w, p.east(2), 0, BIG, true, false); bat(p.south(3), 1, 40_000, n); controller(w, p, CTL, ControllerMode.OUTPUT, n); line(w, p.east(), cable(1)); mode(w, p.east(), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[1]; at(20, () -> s[0] = c.amount); at(100, () -> { eq("drain at cable rate", 256 * 80, c.amount - s[0]); near("drain counts as delivery", 256, TransferHistory.get(server).rate(TransferHistory.get(server).moved(n.getId())) / 20, 15); }); at(200, () -> { eq("drains fully, conserved", 40_000, c.amount); eq("battery empty", 0, pool(n)); }); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var a = cell(w, p, BIG, BIG, false, true); bat(p.south(3), 2, 0, n); line(w, p.east(), cable(4), cable(1), cable(4)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(4), CTL, ControllerMode.INPUT, n);
            long[] s = new long[1]; at(20, () -> s[0] = pool(n)); at(70, () -> eq("charge capped by slowest cable", 256 * 50, pool(n) - s[0])); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); bat(p.south(3), 1, 500_000, n); bat(p.south(5), 1, 0, m); controller(w, p, CTL, ControllerMode.OUTPUT, n); line(w, p.east(), cable(1)); controller(w, p.east(2), CTL, ControllerMode.INPUT, m);
            at(100, () -> { eq("networks do not feed each other", 500_000, pool(n)); eq("other battery stays empty", 0, pool(m)); }); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); long total = 777_777 + 9_999_991 + 1; bat(p, 1, 777_777, n); bat(p.east(2), 2, 9_999_991, n); bat(p.east(4), 1, 1, null); eq("pool adds up", total - 1, pool(n));
            eq("link moves energy", total, link(p.east(4), n)); ((NetworkLinked) w.getBlockEntity(p)).unlink(TransferType.ENERGY); eq("unlink keeps total", total, pool(n) + ix().energy(k(p))); link(p, n); eq("relink keeps total", total, pool(n));
            var copy = BatteryIndex.load(ix().save(new net.minecraft.nbt.CompoundTag())); eq("save keeps pool", total, copy.pool(n.getId()).getAmount()); eq("save keeps share", ix().energy(k(p)), copy.energy(k(p)));
            var state = w.getBlockState(p.east(2)); var be = w.getBlockEntity(p.east(2)); long share = ix().energy(k(p.east(2))); w.removeBlock(p.east(2), false); var drops = Block.getDrops(state, w, p.east(2), be); eq("one drop", 1, drops.size());
            eq("drop holds share", share, BlockItem.getBlockEntityData(drops.get(0)).getLong("Energy")); eq("break keeps total", total, pool(n) + share); check("removed from index", ix().tier(k(p.east(2))) == null, "");
            BlockPos q = p.east(6); w.setBlockAndUpdate(q, state); state.getBlock().setPlacedBy(w, q, state, player, drops.get(0)); eq("placing restores energy and link", total, pool(n)); check("linked again", n.getId().equals(ix().network(k(q))), "");
            TranspoNetworks.get(server).delete(server, n); eq("delete network keeps total", total, ix().energy(k(p)) + ix().energy(k(p.east(4))) + ix().energy(k(q))); check("unlinked by delete", ix().network(k(p)) == null, "");
            var empty = bat(p.south(4), 1, 0, null); var es = w.getBlockState(empty); check("empty battery drops clean", !Block.getDrops(es, w, empty, w.getBlockEntity(empty)).get(0).hasTag(), ""); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); bat(p, 1, 1234, null); ix().link(k(p), n.getId(), UUID.randomUUID()); eq("stranger linked", 1234, pool(n)); TranspoNetworks.get(server).update(server, n, "x", Items.REDSTONE, DyeColor.RED, false); check("revoked link removed", ix().network(k(p)) == null, ""); eq("revoked keeps energy", 1234, ix().energy(k(p))); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); bat(p, 4, 1_000_000_000, null); for (int i = 1; i <= 9; i++) bat(p.east(i), 4, 1_000_000_000, n); eq("no overflow", 10_000_000_000L, link(p, n)); eq("big share", 1_000_000_000, ix().energy(k(p))); }
        { var n = net(TransferType.ENERGY); BlockPos b = bat(next(), 1, 300_000, n), far = new BlockPos(5000 + 8, -55, 5008); controller(w, far, CTL, ControllerMode.OUTPUT, n); line(w, far.east(), cable(1)); mode(w, far.east(), Direction.EAST, FaceMode.PUSH); var c = cell(w, far.east(2), 0, BIG, true, false);
            long[] s = new long[1]; at(150, () -> { s[0] = c.amount; check("far chunk unloads", w.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, ""); }); at(200, () -> { eq("no drain into unloaded chunk", s[0], c.amount); eq("far conserved", 300_000, pool(n) + c.amount); }); }
    }
    static long link(BlockPos p, Network n) { ((NetworkLinked) w.getBlockEntity(p)).link(n, player); return pool(n); }
}
