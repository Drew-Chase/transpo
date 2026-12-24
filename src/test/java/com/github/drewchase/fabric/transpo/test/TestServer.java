package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
public class TestServer extends TestRig {
    /** Empty for the checks, "restart" to load their world again, "old" for a world of an older version. */
    private static final String MODE = System.getProperty("transpo.test", "");
    int t = -1, begin = -1;
    /** On a busy computer the engine leaves lines for the next tick, which changes their rates. */
    private static void unlimited() {
        try {
            var budget = com.github.drewchase.fabric.transpo.bus.BusSystem.class.getDeclaredField("tickBudgetNanos");
            budget.setAccessible(true);
            if (MODE.isEmpty()) budget.setLong(null, 1_000_000_000);
        } catch (ReflectiveOperationException e) {
            check("budget", false, e);
        }
    }
    /** Loads the chunks the checks use, and waits until all of them tick. Otherwise rates depend on how fast the computer loads them. */
    private boolean ready(net.minecraft.server.MinecraftServer sv) {
        if (!MODE.isEmpty()) return t == 20;
        boolean all = t >= 20;
        for (int x = -4; x < 4; x++) for (int z = -4; z < 12; z++) {
            if (t == 0) sv.overworld().setChunkForced(x, z, true);
            all &= sv.overworld().isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4));
        }
        // Mobs that wander into a portal would pay for a trip.
        if (t == 0) Game.rule(sv, "doMobSpawning", false);
        if (t == 0) for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) sv.getLevel(Level.NETHER).setChunkForced(x, z, true);
        return all && sv.getLevel(Level.NETHER).isPositionEntityTicking(BlockPos.ZERO);
    }
    private static void savedItems() { try { SavedItemTests.build(); } catch (Exception e) { e.printStackTrace(); check("saved items", false, e); } }
    public void start() {
        if (MODE.equals("client")) return;
        if (MODE.equals("stop")) {
            StopTests.start();
            return;
        }
        StorageTests.register();
        BlockStorages.ENERGY.register(Blocks.BARREL, (l, p) -> CELLS.get(GlobalPos.of(l.dimension(), p)));
        Events.serverTick(sv -> {
            t++;
            if (begin < 0) { if (!ready(sv)) return; begin = t; }
            if (t == begin) { unlimited(); server = sv; w = sv.overworld(); nether = sv.getLevel(Level.NETHER); player = TestPlatform.player(w);
                if (!MODE.isEmpty()) { try { if (MODE.equals("old")) OldWorldTests.build(); else RestartTests.build(); } catch (Exception e) { check("two", false, e); } } else for (Runnable r : new Runnable[]{EnergyTests::build, PumpTests::build, BatteryTests::build, RecipeTests::build, ToolTests::build, UniversalControllerTests::build, NodeTests::build, WirelessControllerTests::build, PortalTests::build, WaterTests::build, LoaderApiTests::build, StorageTests::build, TestServer::savedItems, CargoTests::build}) try { r.run(); } catch (Throwable e) { e.printStackTrace(); check("build", false, e); } }
            now = t - begin;
            for (Step s : java.util.List.copyOf(STEPS)) if (s.at() == t - begin) try { s.run().run(); } catch (Throwable e) { e.printStackTrace(); check("step", false, e); }
            int last = STEPS.stream().mapToInt(Step::at).max().orElse(0);
            if (t > begin && t - begin == last + 5) { System.out.println("RIG DONE passed=" + passed + " failed=" + failed); if (MODE.isEmpty()) try { PlayerTests.save(); { java.nio.file.Files.writeString(java.nio.file.Path.of("expect.txt"), RestartTests.total()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_buses.txt"), RestartTests.buses()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_portals.txt"), PortalTests.snapshot()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_history.txt"), NodeTests.snapshot()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_rest.txt"), StorageTests.snapshot()); } } catch (Exception e) { e.printStackTrace(); } sv.halt(false); }
        });
    }
}
