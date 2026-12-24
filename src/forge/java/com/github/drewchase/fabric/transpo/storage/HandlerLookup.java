package com.github.drewchase.fabric.transpo.storage;
//? if !(neoforge && >=1.20.3) {

import com.github.drewchase.fabric.transpo.Transpo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** One of Forge's capabilities, with its handlers turned into our storages and back. */
class HandlerLookup<S, H> extends WrappingLookup<S, H> {
    private static final int SIDES = Direction.values().length + 1;

    private final ResourceLocation id;
    private final Capability<H> capability;
    private final Function<Supplier<@Nullable S>, H> expose;
    private final List<Source<S>> sources = new ArrayList<>();

    HandlerLookup(String name, Capability<H> capability, Function<H, S> wrap, Function<Supplier<@Nullable S>, H> expose) {
        super(wrap);
        id = Transpo.id(name);
        this.capability = capability;
        this.expose = expose;
        //? if >=1.21.6 {
        /*AttachCapabilitiesEvent.BlockEntities.BUS.addListener(this::attach);
        *///?} else
        MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class, this::attach);
    }

    private record Source<S>(Predicate<BlockEntity> blocks, BiFunction<BlockEntity, @Nullable Direction, @Nullable S> storage) {
    }

    @Override
    @SuppressWarnings("unchecked")
    public <B extends BlockEntity> void register(BlockEntityType<B> type, BiFunction<B, @Nullable Direction, @Nullable S> storage) {
        sources.add(new Source<>(blockEntity -> blockEntity.getType() == type, (blockEntity, side) -> storage.apply((B) blockEntity, side)));
    }

    /** Forge only asks block entities, so the block must have one. */
    @Override
    public void register(Block block, BiFunction<Level, BlockPos, @Nullable S> storage) {
        sources.add(new Source<>(blockEntity -> blockEntity.getBlockState().is(block), (blockEntity, side) -> storage.apply(blockEntity.getLevel(), blockEntity.getBlockPos())));
    }

    private void attach(AttachCapabilitiesEvent/*? if >=1.21.9 {*//*.BlockEntities*//*?} else {*/<BlockEntity>/*?}*/ event) {
        BlockEntity blockEntity = event.getObject();
        for (Source<S> source : sources) {
            if (!source.blocks.test(blockEntity)) continue;
            Provider provider = new Provider(blockEntity, source);
            event.addCapability(id, provider);
            event.addListener(provider::invalidate);
            return;
        }
    }

    static int index(@Nullable Direction side) {
        return side == null ? SIDES - 1 : side.ordinal();
    }

    private final class Provider implements ICapabilityProvider {
        private final BlockEntity blockEntity;
        private final Source<S> source;
        @SuppressWarnings("unchecked")
        private final LazyOptional<H>[] handlers = new LazyOptional[SIDES];

        private Provider(BlockEntity blockEntity, Source<S> source) {
            this.blockEntity = blockEntity;
            this.source = source;
        }

        @Override
        public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> wanted, @Nullable Direction side) {
            if (wanted != capability || source.storage.apply(blockEntity, side) == null) return LazyOptional.empty();
            LazyOptional<H> handler = handlers[index(side)];
            if (handler == null) handler = handlers[index(side)] = LazyOptional.of(() -> expose.apply(() -> source.storage.apply(blockEntity, side)));
            return handler.cast();
        }

        private void invalidate() {
            for (int i = 0; i < SIDES; i++) {
                LazyOptional<H> handler = handlers[i];
                handlers[i] = null;
                if (handler != null) handler.invalidate();
            }
        }
    }

    /** The place whose block entity answers for a position. */
    BlockPos owner(Level level, BlockPos pos) {
        return pos;
    }

    /** For blocks that hold something without a block entity. */
    @Nullable H withoutBlockEntity(Level level, BlockPos pos, @Nullable Direction side) {
        return null;
    }

    @Override
    public @Nullable S find(Level level, BlockPos pos, @Nullable Direction side) {
        BlockEntity blockEntity = level.getBlockEntity(owner(level, pos));
        return storage(blockEntity == null ? withoutBlockEntity(level, pos, side) : blockEntity.getCapability(capability, side).orElse(null));
    }

    @Override
    public BlockStorages.Cache<S> cache(ServerLevel level, BlockPos pos) {
        return new Cached(level, pos.immutable());
    }

    private final class Cached implements BlockStorages.Cache<S> {
        private final ServerLevel level;
        private final BlockPos pos;
        @SuppressWarnings("unchecked")
        private final LazyOptional<H>[] handlers = new LazyOptional[SIDES];
        /** Null for our own storages, which have to be asked for. */
        private final Object[] storages = new Object[SIDES];

        private Cached(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @Override
        @SuppressWarnings("unchecked")
        public @Nullable S find(@Nullable Direction side) {
            int index = index(side);
            LazyOptional<H> handler = handlers[index];
            if (handler == null || !handler.isPresent()) {
                handlers[index] = null;
                storages[index] = null;
                BlockEntity blockEntity = level.getBlockEntity(owner(level, pos));
                if (blockEntity == null) return storage(withoutBlockEntity(level, pos, side));
                handler = blockEntity.getCapability(capability, side);
                if (!handler.isPresent()) return null;
                handlers[index] = handler;
            }
            if (storages[index] != null) return (S) storages[index];
            H found = handler.orElse(null);
            S storage = storage(found);
            if (!(found instanceof Exposed<?>)) storages[index] = storage;
            return storage;
        }
    }
}
//?}
