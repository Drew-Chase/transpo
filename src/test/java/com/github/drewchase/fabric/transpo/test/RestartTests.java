package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import net.minecraft.core.*;
import java.nio.file.*;
public class RestartTests extends TestRig {
    static String total() { var ix = BatteryIndex.get(server); long sum = 0; for (GlobalPos p : ix.positions()) if (ix.network(p) == null) sum += ix.energy(p); for (var n : ix.networks()) sum += ix.pool(n).getAmount(); return ix.positions().size() + " " + ix.networks().size() + " " + sum; }
    /** Every bus with its tier, sides and order. */
    static String buses() {
        var lines = new java.util.TreeSet<String>();
        for (var level : server.getAllLevels()) { BusGraph graph = BusSystem.get(server).graph(level); for (long pos : graph.positions()) lines.add(level.dimension().location() + " " + pos + " " + graph.node(pos)); }
        return lines.size() + " " + String.join(",", lines).hashCode();
    }
    static long start, sum; static int n;
    private static String differences(String[] before, String[] after) {
        StringBuilder found = new StringBuilder(before.length + " " + after.length);
        for (int i = 0; i < Math.min(before.length, after.length); i++) if (!before[i].equals(after[i])) found.append(", ").append(before[i]).append(" -> ").append(after[i]);
        return found.toString();
    }

    static void build() throws Exception {
        check("restart keeps history and names", NodeTests.snapshot().equals(Files.readString(Path.of("expect_history.txt"))) && NodeTests.snapshot().startsWith("Far away "), differences(Files.readString(Path.of("expect_history.txt")).split(" "), NodeTests.snapshot().split(" ")));
        check("restart keeps batteries", total().equals(Files.readString(Path.of("expect.txt"))), total() + " vs " + Files.readString(Path.of("expect.txt")));
        check("restart keeps buses", buses().equals(Files.readString(Path.of("expect_buses.txt"))) && !buses().startsWith("0 "), buses() + " vs " + Files.readString(Path.of("expect_buses.txt")));
        StorageTests.again(Files.readString(Path.of("expect_rest.txt")));
        SavedItemTests.checkChest();
        PortalTests.again();
        PipeTests.again(Files.readString(Path.of("expect_pipes.txt")));
        ControllerPipeTests.again(Files.readString(Path.of("expect_controllers.txt")));
        UnlimitedTests.again(Files.readString(Path.of("expect_unlimited.txt")));
        DebugTests.again(Files.readString(Path.of("expect_debug.txt")));
        ConfigTests.again(Files.readString(Path.of("expect_config.txt")));
        for (int x = 0; x < 5; x++) for (int z = 8; z < 15; z++) w.setChunkForced(20 + x, z, true);
        TestPlatform.beforeTick(() -> start = System.nanoTime()); Events.serverTick(s -> { sum += System.nanoTime() - start; n++; });
        for (int x = 0; x < 5; x++) for (int z = 0; z < 8; z++) w.setChunkForced(20 + x, z, true);
        at(100, () -> { sum = 0; n = 0; }); at(200, () -> { System.out.println("RIG tick ms before " + sum / 1e6 / n);
            for (int i = 0; i < 500; i++) { BlockPos p = new BlockPos(321 + i % 10 * 7, -55, i / 10 * 2 + 1); cell(w, p, 1L << 50, 1L << 50, false, true); cell(w, p.east(4), 0, 1L << 50, true, false); line(w, p.east(), cable(4), cable(4), cable(4)); mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(3), Direction.EAST, FaceMode.PUSH); } });
        at(300, () -> { sum = 0; n = 0; }); at(500, () -> { System.out.println("RIG tick ms with 500 sources " + sum / 1e6 / n); long a = CELLS.values().stream().mapToLong(c -> c.amount).sum(); eq("500 lines conserved", 500 * (1L << 50), a); check("all 500 moved", CELLS.values().stream().filter(c -> c.maxInsert > 0 && c.amount > 0).count() == 500, ""); });
        at(510, () -> { PortalTests.many(); check("100 portals formed", PortalTests.MANY.stream().allMatch(p -> p.shape() != null), ""); }); at(560, () -> { sum = 0; n = 0; }); at(700, () -> { System.out.println("RIG tick ms with 500 sources and 100 portals " + sum / 1e6 / n); check("portals stay", PortalTests.MANY.stream().allMatch(p -> p.shape() != null && PortalTests.mod(p).getAmount() == 100_000), ""); });
    }
}
