package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import static com.github.drewchase.fabric.transpo.test.TestRig.check;
import static com.github.drewchase.fabric.transpo.test.TestRig.eq;
import static com.github.drewchase.fabric.transpo.test.TestRig.next;
import static com.github.drewchase.fabric.transpo.test.TestRig.w;

/** What pipes and machines of other mods see and do, through the loader's own API. */
final class LoaderApiTests {
    private static final long BUCKET = FluidStorage.BUCKET;

    private LoaderApiTests() {
    }

    static void build() {
        tanks();
        pump();
        generator();
        module();
    }

    private static void tanks() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.TANKS.get(0).defaultBlockState());
        w.setBlockAndUpdate(pos.above(), TranspoRegistries.TANKS.get(0).defaultBlockState());
        TankBlockEntity tank = (TankBlockEntity) w.getBlockEntity(pos);
        eq("api: joined tanks take up to their capacity", 64 * BUCKET, TestPlatform.insertFluid(w, pos, Direction.NORTH, Fluids.WATER, 1000 * BUCKET, false));
        eq("api: trying changes nothing", 0, tank.group().getAmount());
        eq("api: tank fills", 40 * BUCKET, TestPlatform.insertFluid(w, pos, Direction.NORTH, Fluids.WATER, 40 * BUCKET, true));
        eq("api: tank refuses a second fluid", 0, TestPlatform.insertFluid(w, pos.above(), Direction.UP, Fluids.LAVA, BUCKET, true));
        eq("api: both tanks show the group", 40 * BUCKET, TestPlatform.fluid(w, pos.above(), Direction.UP));
        eq("api: trying to drain changes nothing", 40 * BUCKET, TestPlatform.extractFluid(w, pos, Direction.DOWN, Fluids.WATER, 1000 * BUCKET, false));
        eq("api: tank drains", 15 * BUCKET, TestPlatform.extractFluid(w, pos, Direction.DOWN, Fluids.WATER, 15 * BUCKET, true));
        eq("api: tank keeps the rest", 25 * BUCKET, tank.group().getAmount());
        eq("api: tank drains to the last thousandth", 25 * BUCKET - BUCKET / 1000, TestPlatform.extractFluid(w, pos, Direction.DOWN, Fluids.WATER, 25 * BUCKET - BUCKET / 1000, true));
        eq("api: and that one too", BUCKET / 1000, TestPlatform.extractFluid(w, pos, Direction.DOWN, Fluids.WATER, BUCKET / 1000, true));
        eq("api: tank is empty", 0, tank.group().getAmount());
    }

    private static void pump() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.PUMPS.get(0).defaultBlockState().setValue(PumpBlock.FACING, Direction.DOWN));
        long capacity = ((PumpBlock) TranspoRegistries.PUMPS.get(0)).energyCapacity();
        eq("api: nozzle shows no energy", -1, TestPlatform.insertEnergy(w, pos, Direction.DOWN, 10, true));
        eq("api: nozzle shows no fluid", -1, TestPlatform.fluid(w, pos, Direction.DOWN));
        eq("api: pump takes energy", capacity, TestPlatform.insertEnergy(w, pos, Direction.UP, 1L << 30, true));
        eq("api: pump shows its energy", capacity, TestPlatform.energy(w, pos, Direction.EAST));
        eq("api: pump keeps its energy", 0, TestPlatform.extractEnergy(w, pos, Direction.UP, 10, true));
        eq("api: pump takes no fluid", 0, TestPlatform.insertFluid(w, pos, Direction.UP, Fluids.WATER, BUCKET, true));
    }

    private static void generator() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        VoidGeneratorBlockEntity generator = (VoidGeneratorBlockEntity) w.getBlockEntity(pos);
        long worth = Settings.GENERATOR_ENERGY.get();
        eq("api: trying an item burns nothing", 5, TestPlatform.insertItem(w, pos, Direction.UP, Items.DIRT, 5, false));
        eq("api: and makes nothing", 0, generator.energyAmount());
        eq("api: generator takes items", 60, TestPlatform.insertItem(w, pos, Direction.UP, Items.DIRT, 60, true));
        eq("api: items become energy", 60 * worth, generator.energyAmount());
        eq("api: generator takes no energy", 0, TestPlatform.insertEnergy(w, pos, Direction.UP, 10, true));
        eq("api: generator gives energy", 10 * worth, TestPlatform.extractEnergy(w, pos, Direction.UP, 10 * worth, true));
        eq("api: what is left", 50 * worth, TestPlatform.energy(w, pos, Direction.UP));
    }

    private static void module() {
        BlockPos pos = next();
        w.setBlockAndUpdate(pos, TranspoRegistries.ENTITY_PORTAL_POWER_MODULE.defaultBlockState());
        eq("api: trying does not use up the module's rate", Settings.PORTAL_INPUT.get(), TestPlatform.insertEnergy(w, pos, Direction.UP, 1L << 30, false));
        eq("api: module takes its rate", Settings.PORTAL_INPUT.get(), TestPlatform.insertEnergy(w, pos, Direction.UP, 1L << 30, true));
        eq("api: from all sides together", 0, TestPlatform.insertEnergy(w, pos, Direction.EAST, 1L << 30, true));
        eq("api: module gives nothing", 0, TestPlatform.extractEnergy(w, pos, Direction.UP, 10, true));
        check("api: module shows its energy", TestPlatform.energy(w, pos, Direction.UP) == Settings.PORTAL_INPUT.get(), "");
    }
}
