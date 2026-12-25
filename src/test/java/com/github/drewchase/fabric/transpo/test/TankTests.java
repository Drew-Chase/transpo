package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
/** Buckets in the hand of a real player, on tanks. */
public class TankTests extends TestRig {
    static final long B = FluidStorage.BUCKET;
    /** A click as the server handles it: first the block, then the item in the hand. */
    static ItemStack click(ServerPlayer p, BlockPos pos, ItemStack held) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held); p.gameMode.useItemOn(p, w, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -.5), Direction.NORTH, pos, false)); return p.getMainHandItem(); }
    static void build() {
        BlockPos p = next(); w.setBlockAndUpdate(p, TranspoRegistries.TANKS.get(0).defaultBlockState()); var tank = (TankBlockEntity) w.getBlockEntity(p);
        ServerPlayer[] who = new ServerPlayer[1];
        at(10, () -> { var sp = who[0] = PortalTests.real("bucketeer", w, Vec3.atCenterOf(p.north(2))); sp.setGameMode(GameType.SURVIVAL); sp.getInventory().clearContent();
            var left = click(sp, p, new ItemStack(Items.WATER_BUCKET)); eq("water bucket fills a tank", B, tank.amount()); check("the bucket is empty then", left.is(Items.BUCKET), left); check("no water next to the tank", w.getFluidState(p.north()).isEmpty(), w.getBlockState(p.north())); });
        at(15, () -> check("emptying a bucket is heard", Game.heard(net.minecraft.sounds.SoundEvents.BUCKET_EMPTY), ""));
        at(35, () -> check("filling a bucket is heard", Game.heard(net.minecraft.sounds.SoundEvents.BUCKET_FILL), ""));
        at(45, () -> check("lava sounds like lava", Game.heard(net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_LAVA), ""));
        at(20, () -> { var left = click(who[0], p, new ItemStack(Items.LAVA_BUCKET)); eq("lava does not mix with water", B, tank.amount()); check("the lava stays in its bucket", left.is(Items.LAVA_BUCKET) && w.getFluidState(p.north()).isEmpty(), left + " " + w.getBlockState(p.north())); });
        at(30, () -> { var left = click(who[0], p, new ItemStack(Items.BUCKET, 3)); eq("empty bucket empties a tank", 0, tank.amount()); check("one of three buckets is full", left.is(Items.BUCKET) && left.getCount() == 2 && who[0].getInventory().countItem(Items.WATER_BUCKET) == 1, left + " " + who[0].getInventory().countItem(Items.WATER_BUCKET)); });
        at(40, () -> { var left = click(who[0], p, new ItemStack(Items.LAVA_BUCKET)); eq("lava fills it when it is empty", B, tank.amount()); check("lava is lava", tank.fluid().getFluid() == net.minecraft.world.level.material.Fluids.LAVA && left.is(Items.BUCKET), tank.fluid() + " " + left);
            who[0].setGameMode(GameType.CREATIVE); left = click(who[0], p, new ItemStack(Items.LAVA_BUCKET)); eq("creative players fill it too", 2 * B, tank.amount()); check("and keep their bucket", left.is(Items.LAVA_BUCKET), left); });
        at(50, () -> { int least = (int) (tank.storage().getCapacity() / B); for (int i = 2; i < least + 2; i++) click(who[0], p, new ItemStack(Items.LAVA_BUCKET)); eq("a full tank takes no more", least * B, tank.amount()); check("and nothing spills", w.getFluidState(p.north()).isEmpty(), w.getBlockState(p.north())); server.getPlayerList().remove(who[0]); });
    }
}
