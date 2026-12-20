package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.block.entity.ItemNetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jetbrains.annotations.Nullable;

public final class ItemTransferKind implements TransferKind<ItemVariant> {
    public static final ItemTransferKind INSTANCE = new ItemTransferKind();

    private ItemTransferKind() {
    }

    @Override
    public TransferType type() {
        return TransferType.ITEM;
    }

    @Override
    public Endpoint<ItemVariant> endpoint(ServerLevel level, BlockPos pos, Direction side) {
        return new ItemEndpoint(BlockApiCache.create(ItemStorage.SIDED, level, pos), side);
    }

    @Override
    public boolean supports(ServerLevel level, BlockPos pos, Direction side, FaceMode mode) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, side);
        if (storage == null) return false;
        return switch (mode) {
            case IGNORE -> true;
            case PULL -> storage.supportsExtraction();
            case PUSH -> storage.supportsInsertion();
        };
    }

    @Override
    public @Nullable BlockPos partner(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return pos.relative(ChestBlock.getConnectedDirection(state));
    }

    @Override
    public CompoundTag save(ItemVariant resource) {
        return resource.toNbt();
    }

    @Override
    public @Nullable ItemVariant load(CompoundTag tag) {
        ItemVariant variant = ItemVariant.fromNbt(tag);
        return variant.isBlank() ? null : variant;
    }

    @Override
    public void drop(ServerLevel level, BlockPos pos, ItemVariant resource, long amount) {
        int stackSize = resource.getItem().getMaxStackSize();
        while (amount > 0) {
            int count = (int) Math.min(stackSize, amount);
            level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, resource.toStack(count)));
            amount -= count;
        }
    }

    @Override
    public void passed(ServerLevel level, BlockPos controller, ItemVariant resource) {
        if (level.getBlockEntity(controller) instanceof ItemNetworkControllerBlockEntity blockEntity) blockEntity.display(resource.getItem());
    }

    private record ItemEndpoint(BlockApiCache<Storage<ItemVariant>, Direction> cache, Direction side) implements Endpoint<ItemVariant> {
        @Override
        public boolean exists() {
            return cache.find(side) != null;
        }

        @Override
        public Object2LongMap<ItemVariant> contents(long limit) {
            Storage<ItemVariant> storage = cache.find(side);
            if (storage == null || !storage.supportsExtraction()) return Object2LongMaps.emptyMap();
            Object2LongLinkedOpenHashMap<ItemVariant> contents = null;
            try (Transaction transaction = Transaction.openOuter()) {
                for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
                    ItemVariant resource = view.getResource();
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
        public Object2LongMap<ItemVariant> accept(Object2LongMap<ItemVariant> offered, @Nullable Object2LongMap<ItemVariant> reserved, long limit) {
            Storage<ItemVariant> storage = cache.find(side);
            if (storage == null || !storage.supportsInsertion()) return Object2LongMaps.emptyMap();
            Object2LongLinkedOpenHashMap<ItemVariant> accepted = null;
            try (Transaction transaction = Transaction.openOuter()) {
                if (reserved != null) {
                    for (Object2LongMap.Entry<ItemVariant> entry : reserved.object2LongEntrySet()) {
                        StorageUtil.tryInsertStacking(storage, entry.getKey(), entry.getLongValue(), transaction);
                    }
                }
                for (Object2LongMap.Entry<ItemVariant> entry : offered.object2LongEntrySet()) {
                    long inserted = StorageUtil.tryInsertStacking(storage, entry.getKey(), Math.min(limit, entry.getLongValue()), transaction);
                    if (inserted <= 0) continue;
                    if (accepted == null) accepted = new Object2LongLinkedOpenHashMap<>();
                    accepted.put(entry.getKey(), inserted);
                    limit -= inserted;
                    if (limit <= 0) break;
                }
            }
            return accepted == null ? Object2LongMaps.emptyMap() : accepted;
        }

        @Override
        public long extract(ItemVariant resource, long amount) {
            Storage<ItemVariant> storage = cache.find(side);
            if (storage == null) return 0;
            try (Transaction transaction = Transaction.openOuter()) {
                long extracted = storage.extract(resource, amount, transaction);
                transaction.commit();
                return extracted;
            }
        }

        @Override
        public long insert(ItemVariant resource, long amount) {
            Storage<ItemVariant> storage = cache.find(side);
            if (storage == null) return 0;
            try (Transaction transaction = Transaction.openOuter()) {
                long inserted = StorageUtil.tryInsertStacking(storage, resource, amount, transaction);
                transaction.commit();
                return inserted;
            }
        }
    }
}
