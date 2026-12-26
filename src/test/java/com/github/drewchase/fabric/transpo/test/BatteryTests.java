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
            long[] s = new long[1]; at(20, () -> { eq("no battery, nothing leaves", BIG, a.amount); bat(p.south(3), 1, 0, n); }); at(40, () -> s[0] = pool(n)); at(90, () -> { eq("charge at cable rate", 2048 * 50, pool(n) - s[0]); eq("charge conserved", BIG, a.amount + pool(n)); }); at(130, () -> { var h = TransferHistory.get(server); check("charging is no output", h.output(n.getId()) == null, ""); near("charging is input", 2048, h.rate(h.input(n.getId())) / 20, 110); near("the rate counts charging", 2048, h.rate(n.getId()) / 20, 110); near("the Input controller counts charging", 2048, h.rate(h.moved(n.getId(), ControllerIndex.Port.of(w, p.east(2), TransferType.ENERGY))) / 20, 110); check("charging is a transfer", h.ticksSinceTransfer(n.getId()) <= 1, h.ticksSinceTransfer(n.getId())); });
            at(215, () -> check("charge level shown", w.getBlockState(p.south(3)).getValue(NetworkBatteryBlock.CHARGE) >= 3 && w.getBlockState(p.south(3)).getValue(NetworkBatteryBlock.CHARGE) <= 4, w.getBlockState(p.south(3)) + " " + pool(n))); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var a = cell(w, p, BIG, BIG, false, true); var c = cell(w, p.east(6), 0, 1000, true, false); bat(p.south(3), 1, 0, n);
            line(w, p.east(), cable(1)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(2), CTL, ControllerMode.INPUT, n); controller(w, p.east(4), CTL, ControllerMode.OUTPUT, n); line(w, p.east(5), cable(1)); mode(w, p.east(5), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[3]; s[2] = 1000; at(30, () -> { s[0] = pool(n); s[1] = a.amount; }); for (int i = 31; i <= 130; i++) at(i, () -> { s[2] = Math.min(s[2], c.amount); c.amount -= 100; });
            at(131, () -> { var h = TransferHistory.get(server); near("input minus output is what the batteries gained", (h.rate(h.input(n.getId())) - h.rate(h.output(n.getId()))) / 20, 156, 25); near("battery takes only surplus", 15600, pool(n) - s[0], 400); check("consumer first", s[2] >= 700, s[2]); a.amount = 0; s[2] = 1000; }); for (int i = 132; i <= 200; i++) at(i, () -> { s[2] = Math.min(s[2], c.amount); c.amount -= 100; }); at(201, () -> check("battery takes over when source stops", s[2] >= 100, s[2])); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var c = cell(w, p.east(2), 0, BIG, true, false); bat(p.south(3), 1, 40_000, n); controller(w, p, CTL, ControllerMode.OUTPUT, n); line(w, p.east(), cable(1)); mode(w, p.east(), Direction.EAST, FaceMode.PUSH);
            long[] s = new long[1]; at(20, () -> s[0] = c.amount); at(100, () -> { eq("drain at cable rate", 256 * 80, c.amount - s[0]); var h = TransferHistory.get(server); near("draining is output", 256, h.rate(h.output(n.getId())) / 20, 15); check("draining is no input", h.input(n.getId()) == null, ""); near("the rate counts draining", 256, h.rate(n.getId()) / 20, 15); }); at(200, () -> { eq("drains fully, conserved", 40_000, c.amount); eq("battery empty", 0, pool(n)); }); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); var a = cell(w, p, BIG, BIG, false, true); bat(p.south(3), 2, 0, n); line(w, p.east(), cable(4), cable(1), cable(4)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); controller(w, p.east(4), CTL, ControllerMode.INPUT, n);
            long[] s = new long[1]; at(20, () -> s[0] = pool(n)); at(70, () -> eq("charge capped by slowest cable", 256 * 50, pool(n) - s[0])); }
        joined(); joinedBothWays(); joinedInChain(); joinedWithMachine(); joinedFull();
        { BlockPos p = next(); var n = net(TransferType.ENERGY); long total = 777_777 + 9_999_991 + 1; bat(p, 1, 777_777, n); bat(p.east(2), 2, 9_999_991, n); bat(p.east(4), 1, 1, null); eq("pool adds up", total - 1, pool(n));
            eq("link moves energy", total, link(p.east(4), n)); ((NetworkLinked) w.getBlockEntity(p)).unlink(TransferType.ENERGY); eq("unlink keeps total", total, pool(n) + ix().energy(k(p))); link(p, n); eq("relink keeps total", total, pool(n));
            var copy = BatteryIndex.load(ix().save(new net.minecraft.nbt.CompoundTag())); eq("save keeps pool", total, copy.pool(n.getId()).getAmount()); eq("save keeps share", ix().energy(k(p)), copy.energy(k(p)));
            var state = w.getBlockState(p.east(2)); var be = w.getBlockEntity(p.east(2)); long share = ix().energy(k(p.east(2))); w.removeBlock(p.east(2), false); var drops = Game.drops(state, w, p.east(2), be); eq("one drop", 1, drops.size());
            eq("drop holds share", share, Game.block(drops.get(0)).getLong("Energy")); eq("break keeps total", total, pool(n) + share); check("removed from index", ix().tier(k(p.east(2))) == null, "");
            BlockPos q = p.east(6); w.setBlockAndUpdate(q, state); state.getBlock().setPlacedBy(w, q, state, player, drops.get(0)); eq("placing restores energy and link", total, pool(n)); check("linked again", n.getId().equals(ix().network(k(q))), "");
            TranspoNetworks.get(server).delete(server, n); eq("delete network keeps total", total, ix().energy(k(p)) + ix().energy(k(p.east(4))) + ix().energy(k(q))); check("unlinked by delete", ix().network(k(p)) == null, "");
            var empty = bat(p.south(4), 1, 0, null); var es = w.getBlockState(empty); check("empty battery drops clean", Game.data(Game.drops(es, w, empty, w.getBlockEntity(empty)).get(0)) == null, ""); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); bat(p, 1, 1234, null); ix().link(k(p), n.getId(), UUID.randomUUID()); eq("stranger linked", 1234, pool(n)); TranspoNetworks.get(server).update(server, n, "x", Items.REDSTONE, DyeColor.RED, false); check("revoked link removed", ix().network(k(p)) == null, ""); eq("revoked keeps energy", 1234, ix().energy(k(p))); }
        { BlockPos p = next(); var n = net(TransferType.ENERGY); bat(p, 4, 1_000_000_000, null); for (int i = 1; i <= 9; i++) bat(p.east(i), 4, 1_000_000_000, n); eq("no overflow", 10_000_000_000L, link(p, n)); eq("big share", 1_000_000_000, ix().energy(k(p))); }
        { var n = net(TransferType.ENERGY); BlockPos b = bat(next(), 1, 300_000, n), far = new BlockPos(5000 + 8, -55, 5008); controller(w, far, CTL, ControllerMode.OUTPUT, n); line(w, far.east(), cable(1)); mode(w, far.east(), Direction.EAST, FaceMode.PUSH); var c = cell(w, far.east(2), 0, BIG, true, false);
            long[] s = new long[1]; at(150, () -> { s[0] = c.amount; check("far chunk unloads", w.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, ""); }); at(200, () -> { eq("no drain into unloaded chunk", s[0], c.amount); eq("far conserved", 300_000, pool(n) + c.amount); }); }
    }
    static double in(Network n) { var h = TransferHistory.get(server); return h.rate(h.input(n.getId())) / 20; }
    static double out(Network n) { var h = TransferHistory.get(server); return h.rate(h.output(n.getId())) / 20; }
    /** An Output controller of one network, a cable, and an Input controller of the next. */
    static void join(BlockPos p, Network from, Network to, int tier) { controller(w, p, CTL, ControllerMode.OUTPUT, from); line(w, p.east(), cable(tier)); controller(w, p.east(2), CTL, ControllerMode.INPUT, to); }
    /** The batteries of one network charge those of the next one. */
    static void joined() {
        BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); bat(p.south(3), 1, 500_000, n); bat(p.south(5), 1, 0, m); join(p, n, m, 1);
        long[] s = new long[1]; at(30, () -> s[0] = pool(m)); at(130, () -> { eq("a network charges the next one at cable rate", 256 * 100, pool(m) - s[0]); eq("joined networks lose nothing", 500_000, pool(n) + pool(m)); near("it is output of the first", 256, out(n), 15); near("and input of the second", 256, in(m), 15); check("and nothing else", TransferHistory.get(server).input(n.getId()) == null && TransferHistory.get(server).output(m.getId()) == null, ""); });
        at(140, () -> w.removeBlock(p.east(), false)); at(145, () -> s[0] = pool(m)); at(200, () -> eq("without the cable it stops", s[0], pool(m)));
    }
    /** Each leads into the other one, so the same energy could go around forever. */
    static void joinedBothWays() {
        BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); bat(p.south(6), 1, 500_000, n); bat(p.south(8), 1, 0, m); join(p, n, m, 1); join(p.south(3), m, n, 1);
        at(130, () -> { eq("networks in a circle pass nothing around", 500_000, pool(n)); eq("in neither direction", 0, pool(m)); });
    }
    static void joinedInChain() {
        BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); var o = net(TransferType.ENERGY); bat(p.south(6), 1, 500_000, n); bat(p.south(8), 1, 0, o); join(p, n, m, 2); join(p.south(3), m, o, 1);
        at(130, () -> { check("energy crosses a network without batteries", pool(o) > 256 * 90, pool(o)); eq("nothing is lost on the way", 500_000, pool(n) + pool(o)); near("the network between has input", 256, in(m), 15); near("and as much output", 256, out(m), 15); });
    }
    /** What a machine behind the next network takes comes first, through the same cable. */
    static void joinedWithMachine() {
        BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); bat(p.south(3), 1, 500_000, n); bat(p.south(5), 1, 0, m); join(p, n, m, 1); controller(w, p.east(4), CTL, ControllerMode.OUTPUT, m); line(w, p.east(5), cable(1)); mode(w, p.east(5), Direction.EAST, FaceMode.PUSH); var c = cell(w, p.east(6), 0, 1000, true, false);
        long[] s = new long[3]; at(30, () -> { s[0] = pool(n); s[1] = pool(m); s[2] = 1000; }); for (int i = 31; i <= 130; i++) at(i, () -> { s[2] = Math.min(s[2], c.amount); c.amount -= 100; });
        at(131, () -> { check("a machine behind both is supplied", s[2] >= 700, s[2]); check("the cable carries no more than it can", s[0] - pool(n) <= 256 * 102, s[0] - pool(n)); check("the rest charges", pool(m) > s[1] + 100 * 100, pool(m) - s[1]); });
    }
    static void joinedFull() {
        BlockPos p = next(); var n = net(TransferType.ENERGY); var m = net(TransferType.ENERGY); long full = BatteryIndex.capacity(BusTier.TIER_1); bat(p.south(3), 1, 500_000, n); bat(p.south(5), 1, full - 1000, m); join(p, n, m, 2);
        at(60, () -> { eq("it stops when the next one is full", full, pool(m)); eq("and keeps the rest", 499_000, pool(n)); });
    }
    static long link(BlockPos p, Network n) { ((NetworkLinked) w.getBlockEntity(p)).link(n, player); return pool(n); }
}
