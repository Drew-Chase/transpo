package com.github.drewchase.fabric.transpo.storage;
//? if neoforge && >=1.20.3 {

/*import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/^* One of NeoForge's capabilities, with its handlers turned into our storages and back. *^/
final class CapabilityLookup<S, H> extends WrappingLookup<S, H> {
    /^* Our blocks, until NeoForge asks for them. *^/
    static final List<Consumer<RegisterCapabilitiesEvent>> SOURCES = new ArrayList<>();

    private final BlockCapability<H, @Nullable Direction> capability;
    private final Function<Supplier<@Nullable S>, H> expose;

    CapabilityLookup(BlockCapability<H, @Nullable Direction> capability, Function<H, S> wrap, Function<Supplier<@Nullable S>, H> expose) {
        super(wrap);
        this.capability = capability;
        this.expose = expose;
    }

    private @Nullable H expose(Supplier<@Nullable S> storage) {
        return storage.get() == null ? null : expose.apply(storage);
    }

    @Override
    public <B extends BlockEntity> void register(BlockEntityType<B> type, BiFunction<B, @Nullable Direction, @Nullable S> storage) {
        SOURCES.add(event -> event.registerBlockEntity(capability, type, (blockEntity, side) -> expose(() -> storage.apply(blockEntity, side))));
    }

    @Override
    public void register(Block block, BiFunction<Level, BlockPos, @Nullable S> storage) {
        SOURCES.add(event -> event.registerBlock(capability, (level, pos, state, blockEntity, side) -> expose(() -> storage.apply(level, pos)), block));
    }

    @Override
    public @Nullable S find(Level level, BlockPos pos, @Nullable Direction side) {
        return storage(level.getCapability(capability, pos, side));
    }

    @Override
    public BlockStorages.Cache<S> cache(ServerLevel level, BlockPos pos) {
        return new Cached(level, pos.immutable());
    }

    private final class Cached implements BlockStorages.Cache<S> {
        private final ServerLevel level;
        private final BlockPos pos;
        @SuppressWarnings("unchecked")
        private final BlockCapabilityCache<H, @Nullable Direction>[] handlers = new BlockCapabilityCache[Direction.values().length + 1];
        /^* The last handler of each side, and its storage. *^/
        private final Object[] known = new Object[handlers.length];
        private final Object[] storages = new Object[handlers.length];

        private Cached(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @Override
        @SuppressWarnings("unchecked")
        public @Nullable S find(@Nullable Direction side) {
            int index = side == null ? handlers.length - 1 : side.ordinal();
            if (handlers[index] == null) handlers[index] = BlockCapabilityCache.create(capability, level, pos, side);
            H handler = handlers[index].getCapability();
            if (handler == null || handler instanceof Exposed<?>) return storage(handler);
            if (known[index] != handler) {
                known[index] = handler;
                storages[index] = storage(handler);
            }
            return (S) storages[index];
        }
    }
}
*///?}
