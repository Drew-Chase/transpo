package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.item.*;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;
import java.util.*;
import java.util.function.*;
public class TestRig {
    static final Map<GlobalPos, SimpleEnergyStorage> CELLS = new HashMap<>();
    static final List<Step> STEPS = new ArrayList<>();
    static int passed, failed;
    record Step(int at, Runnable run) {}
    static MinecraftServer server; static ServerLevel w, nether;
    static int slot = 0; static net.minecraft.world.entity.player.Player player;
    static BlockPos next() { int s = slot++; BlockPos p = new BlockPos((s % 8) * 16 - 64, -55, (s / 8) * 16 - 64); w.setChunkForced(p.getX() >> 4, p.getZ() >> 4, true); return p; }
    static int now;
    static void at(int t, Runnable r) { STEPS.add(new Step(t, r)); }
    /** Runs once something happened, or after the longest wait, so the check in it can fail. For what depends on the speed of the computer, such as loading chunks. */
    static void once(java.util.function.BooleanSupplier happened, int longest, Runnable r) { if (longest <= 0 || happened.getAsBoolean()) r.run(); else at(now + 1, () -> once(happened, longest - 1, r)); }
    static void check(String name, boolean ok, Object detail) { if (ok) passed++; else failed++; System.out.println("RIG " + (ok ? "ok   " : "FAIL ") + name + "  " + detail); }
    static void eq(String name, long want, long got) { check(name, want == got, "want " + want + " got " + got); }
    static void near(String name, double want, double got, double tol) { check(name, Math.abs(want - got) <= tol, "want ~" + want + " got " + got); }
    static SimpleEnergyStorage cell(ServerLevel l, BlockPos p, long amount, long cap, boolean in, boolean out) {
        l.setBlockAndUpdate(p, Blocks.BARREL.defaultBlockState());
        SimpleEnergyStorage s = new SimpleEnergyStorage(cap, in ? Long.MAX_VALUE : 0, out ? Long.MAX_VALUE : 0); s.amount = amount; CELLS.put(GlobalPos.of(l.dimension(), p), s); return s; }
    static Block cable(int tier) { return TransferBusBlock.of(EnergyTransferKind.INSTANCE, BusTier.byOrdinal(tier - 1)); }
    static void line(ServerLevel l, BlockPos from, Block... blocks) { for (int i = 0; i < blocks.length; i++) l.setBlockAndUpdate(from.east(i), blocks[i].defaultBlockState()); }
    static void mode(ServerLevel l, BlockPos p, Direction d, FaceMode m) { BusSystem.get(server).setMode(l, p, d, m); }
    static Network net(TransferType type) { Network n = Network.create(player, type, "n" + slot + type, Items.REDSTONE, DyeColor.RED, true); TranspoNetworks.get(server).add(n); return n; }
    static void controller(ServerLevel l, BlockPos p, Block b, ControllerMode m, Network n) { l.setBlockAndUpdate(p, b.defaultBlockState().setValue(NetworkControllerBlock.MODE, m)); if (n != null) NetworkControllerBlock.link(l, p, n, player); }
}
