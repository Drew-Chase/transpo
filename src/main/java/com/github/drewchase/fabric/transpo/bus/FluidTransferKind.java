package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.BlockStorages;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.Storage;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public final class FluidTransferKind implements TransferKind<FluidKey> {
    public static final FluidTransferKind INSTANCE = new FluidTransferKind();
    private static final int SPILL_RADIUS = 8;
    private static final int SPILL_SEARCH = 4096;

    private FluidTransferKind() {
    }

    public static String buckets(long amount) {
        if (amount == 0) return "0 B";
        if (amount < FluidStorage.BUCKET) return amount * 1000 / FluidStorage.BUCKET + " mB";
        double buckets = (double) amount / FluidStorage.BUCKET;
        if (buckets >= 1_000_000) return String.format(Locale.ROOT, "%.1fM B", buckets / 1_000_000);
        if (buckets >= 10_000) return String.format(Locale.ROOT, "%.1fk B", buckets / 1000);
        return (buckets == Math.rint(buckets) ? Long.toString((long) buckets) : String.format(Locale.ROOT, "%.1f", buckets)) + " B";
    }

    @Override
    public TransferType type() {
        return TransferType.FLUID;
    }

    @Override
    public boolean enabled() {
        return Settings.FLUIDS.on();
    }

    @Override
    public long amount(BusTier tier) {
        long amount = Settings.fluidAmount(tier);
        return amount == 0 ? UNLIMITED : amount * FluidStorage.BUCKET / 1000;
    }

    @Override
    public long buffer(BusTier tier) {
        long amount = amount(tier);
        return amount == UNLIMITED ? 4_096 * FluidStorage.BUCKET : Math.max(FluidStorage.BUCKET, amount);
    }

    @Override
    public long own() {
        return FluidStorage.BUCKET;
    }

    @Override
    public int interval(BusTier tier) {
        return Settings.fluidInterval(tier);
    }

    @Override
    public int hold(BusTier tier) {
        return Settings.fluidHold(tier);
    }

    @Override
    public long unit() {
        return FluidStorage.BUCKET;
    }

    @Override
    public String format(long amount) {
        return buckets(amount);
    }

    @Override
    public BlockStorages.Lookup<Storage<FluidKey>> lookup() {
        return BlockStorages.FLUIDS;
    }

    @Override
    public @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
        return null;
    }

    @Override
    public CompoundTag save(FluidKey resource) {
        return resource.save();
    }

    @Override
    public @Nullable FluidKey load(CompoundTag tag) {
        FluidKey variant = FluidKey.load(tag);
        return variant.isBlank() ? null : variant;
    }

    @Override
    public void drop(ServerLevel level, BlockPos pos, FluidKey resource, long amount) {
        long blocks = amount / FluidStorage.BUCKET;
        BlockState fluid = resource.getFluid().defaultFluidState().createLegacyBlock();
        if (blocks <= 0 || fluid.isAir()) return;
        if (level./*? if >=1.21.11 {*//*environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES, pos)*//*?} else {*/dimensionType().ultraWarm()/*?}*/ && resource.getFluid().builtInRegistryHolder().is(FluidTags.WATER)) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
            return;
        }
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        LongOpenHashSet seen = new LongOpenHashSet();
        queue.enqueue(pos.asLong());
        seen.add(pos.asLong());
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty() && blocks > 0 && seen.size() < SPILL_SEARCH) {
            at.set(queue.dequeueLong());
            BlockState state = level.getBlockState(at);
            if (!state.isAir() && !state.canBeReplaced(resource.getFluid())) continue;
            if (!state.getFluidState().isSource()) {
                level.setBlock(at, fluid, 3);
                blocks--;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = at.relative(direction);
                if (next.distManhattan(pos) <= SPILL_RADIUS && !level.isOutsideBuildHeight(next) && level.isLoaded(next) && seen.add(next.asLong())) queue.enqueue(next.asLong());
            }
        }
    }

    @Override
    public void passed(ServerLevel level, BlockPos controller, FluidKey resource) {
        if (level.getBlockEntity(controller) instanceof NetworkControllerBlockEntity blockEntity) blockEntity.display(icon(resource));
    }

    @Override
    public boolean matches(BusFilter filter, FluidKey resource) {
        return filter.allows(icon(resource));
    }

    @Override
    public Item icon(FluidKey resource) {
        Item bucket = /*? if >=26.4 {*//*net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(resource.getFluid().getBucket())*//*?} else {*/resource.getFluid().getBucket()/*?}*/;
        return bucket == Items.AIR ? Items.BUCKET : bucket;
    }
}
