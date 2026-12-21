package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Predicate;

public final class FluidTransferKind implements TransferKind<FluidVariant> {
    public static final FluidTransferKind INSTANCE = new FluidTransferKind();
    private static final int SPILL_RADIUS = 8;
    private static final int SPILL_SEARCH = 4096;

    private FluidTransferKind() {
    }

    public static String buckets(long amount) {
        if (amount == 0) return "0 B";
        if (amount < FluidConstants.BUCKET) return amount * 1000 / FluidConstants.BUCKET + " mB";
        double buckets = (double) amount / FluidConstants.BUCKET;
        if (buckets >= 1_000_000) return String.format(Locale.ROOT, "%.1fM B", buckets / 1_000_000);
        if (buckets >= 10_000) return String.format(Locale.ROOT, "%.1fk B", buckets / 1000);
        return (buckets == Math.rint(buckets) ? Long.toString((long) buckets) : String.format(Locale.ROOT, "%.1f", buckets)) + " B";
    }

    @Override
    public TransferType type() {
        return TransferType.FLUID;
    }

    @Override
    public long amount(BusTier tier) {
        return tier.amount() * FluidConstants.BUCKET;
    }

    @Override
    public long unit() {
        return FluidConstants.BUCKET;
    }

    @Override
    public String format(long amount) {
        return buckets(amount);
    }

    @Override
    public Endpoint<FluidVariant> endpoint(ServerLevel level, BlockPos pos, Direction side) {
        return new FluidEndpoint(BlockApiCache.create(FluidStorage.SIDED, level, pos), side);
    }

    @Override
    public boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode) {
        Storage<FluidVariant> storage = FluidStorage.SIDED.find(level, pos, side);
        if (storage == null) return false;
        return switch (mode) {
            case IGNORE -> true;
            case PULL -> storage.supportsExtraction();
            case PUSH -> storage.supportsInsertion();
        };
    }

    @Override
    public boolean exposes(Level level, BlockPos pos, Direction side) {
        return FluidStorage.SIDED.find(level, pos, side) != null;
    }

    @Override
    public @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
        return null;
    }

    @Override
    public CompoundTag save(FluidVariant resource) {
        return resource.toNbt();
    }

    @Override
    public @Nullable FluidVariant load(CompoundTag tag) {
        FluidVariant variant = FluidVariant.fromNbt(tag);
        return variant.isBlank() ? null : variant;
    }

    @Override
    public void drop(ServerLevel level, BlockPos pos, FluidVariant resource, long amount) {
        long blocks = amount / FluidConstants.BUCKET;
        BlockState fluid = resource.getFluid().defaultFluidState().createLegacyBlock();
        if (blocks <= 0 || fluid.isAir()) return;
        if (level.dimensionType().ultraWarm() && resource.getFluid().is(FluidTags.WATER)) {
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
    public void passed(ServerLevel level, BlockPos controller, FluidVariant resource) {
        if (level.getBlockEntity(controller) instanceof NetworkControllerBlockEntity blockEntity) blockEntity.display(icon(resource));
    }

    @Override
    public boolean matches(BusFilter filter, FluidVariant resource) {
        return filter.allows(icon(resource));
    }

    @Override
    public Item icon(FluidVariant resource) {
        Item bucket = resource.getFluid().getBucket();
        return bucket == Items.AIR ? Items.BUCKET : bucket;
    }

    private record FluidEndpoint(BlockApiCache<Storage<FluidVariant>, Direction> cache, Direction side) implements Endpoint<FluidVariant> {
        @Override
        public Object2LongMap<FluidVariant> contents(long limit, Predicate<FluidVariant> filter) {
            Storage<FluidVariant> storage = cache.find(side);
            if (storage == null || !storage.supportsExtraction()) return Object2LongMaps.emptyMap();
            Object2LongLinkedOpenHashMap<FluidVariant> contents = null;
            try (Transaction transaction = Transaction.openOuter()) {
                for (StorageView<FluidVariant> view : storage.nonEmptyViews()) {
                    FluidVariant resource = view.getResource();
                    if (!filter.test(resource)) continue;
                    long found = contents == null ? 0 : contents.getLong(resource);
                    if (found >= limit) continue;
                    long extracted = view.extract(resource, limit - found, transaction);
                    if (extracted <= 0) continue;
                    if (contents == null) contents = new Object2LongLinkedOpenHashMap<>();
                    contents.addTo(resource, extracted);
                }
            }
            return contents == null ? Object2LongMaps.emptyMap() : contents;
        }

        @Override
        public long extract(FluidVariant resource, long amount) {
            Storage<FluidVariant> storage = cache.find(side);
            if (storage == null) return 0;
            try (Transaction transaction = Transaction.openOuter()) {
                long extracted = storage.extract(resource, amount, transaction);
                transaction.commit();
                return extracted;
            }
        }

        @Override
        public long insert(FluidVariant resource, long amount, TransactionContext transaction) {
            Storage<FluidVariant> storage = cache.find(side);
            return storage == null || !storage.supportsInsertion() ? 0 : storage.insert(resource, amount, transaction);
        }
    }
}
