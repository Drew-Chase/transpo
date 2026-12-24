package com.github.drewchase.fabric.transpo.test;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;
public class TestServer extends TestRig implements ModInitializer {
    /** Empty for the checks, "restart" to load their world again, "old" for a world of an older version. */
    private static final String MODE = System.getProperty("transpo.test", "");
    int t = -1;
    public void onInitialize() {
        if (MODE.equals("client")) return;
        EnergyStorage.SIDED.registerForBlocks((l, p, s, be, d) -> CELLS.get(GlobalPos.of(l.dimension(), p)), Blocks.BARREL);
        ServerTickEvents.END_SERVER_TICK.register(sv -> {
            t++;
            if (t == 20) { server = sv; w = sv.overworld(); nether = sv.getLevel(Level.NETHER); player = FakePlayer.get(w);
                if (!MODE.isEmpty()) { try { if (MODE.equals("old")) OldWorldTests.build(); else RestartTests.build(); } catch (Exception e) { check("two", false, e); } } else for (Runnable r : new Runnable[]{EnergyTests::build, PumpTests::build, BatteryTests::build, RecipeTests::build, ToolTests::build, UniversalControllerTests::build, NodeTests::build, WirelessControllerTests::build, PortalTests::build, WaterTests::build}) try { r.run(); } catch (Throwable e) { e.printStackTrace(); check("build", false, e); } }
            now = t - 20;
            for (Step s : java.util.List.copyOf(STEPS)) if (s.at() == t - 20) try { s.run().run(); } catch (Throwable e) { e.printStackTrace(); check("step", false, e); }
            int last = STEPS.stream().mapToInt(Step::at).max().orElse(0);
            if (t > 20 && t - 20 == last + 5) { System.out.println("RIG DONE passed=" + passed + " failed=" + failed); if (MODE.isEmpty()) try { { java.nio.file.Files.writeString(java.nio.file.Path.of("expect.txt"), RestartTests.total()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_portals.txt"), PortalTests.snapshot()); java.nio.file.Files.writeString(java.nio.file.Path.of("expect_history.txt"), NodeTests.snapshot()); } } catch (Exception e) { e.printStackTrace(); } sv.halt(false); }
        });
    }
}
