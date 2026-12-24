package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
public class WaterTests extends TestRig {
    static boolean wet(BlockPos p) { BlockState s = w.getBlockState(p); return s.getBlock() instanceof TransferBusBlock && s.getValue(TransferBusBlock.WATERLOGGED) && w.getFluidState(p).isSource(); }
    static boolean dry(BlockPos p) { return w.getBlockState(p).getBlock() instanceof TransferBusBlock && w.getFluidState(p).isEmpty(); }
    static ItemStack bucket(BlockPos p, Item item) {
        player.setShiftKeyDown(false); player.moveTo(p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5, 0, 90); ItemStack s = new ItemStack(item); player.setItemInHand(InteractionHand.MAIN_HAND, s);
        var used = w.getBlockState(p).use(w, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false)); if (used.consumesAction()) return ItemStack.EMPTY;
        return s.use(w, player, InteractionHand.MAIN_HAND).getObject(); }
    static void build() {
        for (TransferKind<?> kind : new TransferKind<?>[]{ItemTransferKind.INSTANCE, FluidTransferKind.INSTANCE, EnergyTransferKind.INSTANCE}) for (Block fluid : new Block[]{Blocks.WATER, Blocks.LAVA}) {
            BlockPos p = next(); Block bus = TransferBusBlock.of(kind, BusTier.byOrdinal(0)); String n = kind.type().id() + " " + fluid.getDescriptionId();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-3, -1, -3), p.offset(3, -1, 3))) w.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
            line(w, p.west(), bus, bus, bus); w.setBlockAndUpdate(p.above(), fluid.defaultBlockState()); w.setBlockAndUpdate(p.north(2), fluid.defaultBlockState());
            at(150, () -> { for (int i = -1; i < 2; i++) check(n + " leaves it", dry(p.east(i)), w.getBlockState(p.east(i))); check(n + " did flow", !w.getFluidState(p.north()).isEmpty(), ""); check(n + " still a line", w.getBlockState(p).getValue(TransferBusBlock.side(Direction.EAST)) == BusLink.PIPE, ""); }); }
        { BlockPos p = next(); w.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState()); w.setBlockAndUpdate(p, Blocks.WATER.defaultBlockState()); Block bus = cable(1);
            RecipeTests.place(new ItemStack(bus), p); check("placed in water holds it", wet(p), w.getBlockState(p)); 
            at(40, () -> { check("water flows out of it", !w.getFluidState(p.north()).isEmpty(), ""); check("bucket empties it", bucket(p, Items.BUCKET).is(Items.WATER_BUCKET) && dry(p), w.getBlockState(p)); check("bucket fills it", bucket(p, Items.WATER_BUCKET).is(Items.BUCKET) && wet(p), w.getBlockState(p));
                bucket(p, Items.LAVA_BUCKET); check("lava does not go in", wet(p), w.getBlockState(p)); w.setBlockAndUpdate(p.above(), Blocks.AIR.defaultBlockState());
                BusSystem.get(server).convert(w, p, (TransferBusBlock) cable(3), true, 9, player); check("upgrade keeps the water", wet(p) && w.getBlockState(p).is(cable(3)), w.getBlockState(p));
                w.setBlockAndUpdate(p.east(), cable(3).defaultBlockState()); check("joining keeps the water", wet(p) && w.getBlockState(p).getValue(TransferBusBlock.side(Direction.EAST)) == BusLink.PIPE, w.getBlockState(p));
                check("turning keeps the water", w.getBlockState(p).rotate(Rotation.CLOCKWISE_90).getValue(TransferBusBlock.WATERLOGGED), "");
                ToolTests.wrench(player, p, Direction.UP, true); check("wrench leaves the water", w.getBlockState(p).is(Blocks.WATER) && w.getFluidState(p).isSource(), w.getBlockState(p)); }); }
        { BlockPos p = next(); w.setBlockAndUpdate(p, Fluids.FLOWING_WATER.getFlowing(4, false).createLegacyBlock()); RecipeTests.place(new ItemStack(cable(1)), p); check("flowing water is not a source", dry(p) || wet(p) && w.getFluidState(p).isSource(), w.getBlockState(p)); System.out.println("RIG info flowing -> " + w.getBlockState(p)); }
        { BlockPos p = next(); var a = cell(w, p, 100_000, 100_000, false, true); var b = cell(w, p.east(3), 0, 100_000, true, false); w.setBlockAndUpdate(p.east(), cable(1).defaultBlockState().setValue(TransferBusBlock.WATERLOGGED, true)); w.setBlockAndUpdate(p.east(2), cable(1).defaultBlockState().setValue(TransferBusBlock.WATERLOGGED, true));
            mode(w, p.east(), Direction.WEST, FaceMode.PULL); mode(w, p.east(2), Direction.EAST, FaceMode.PUSH); at(100, () -> { check("works under water", b.amount > 0, b.amount); eq("nothing lost", 100_000, a.amount + b.amount); check("modes keep the water", wet(p.east()) && wet(p.east(2)), ""); }); }
    }
}
