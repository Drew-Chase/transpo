package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.storage.FluidTraits;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.storage.SimpleFluidStorage;
import com.github.drewchase.fabric.transpo.storage.SnapshotParticipant;
import com.github.drewchase.fabric.transpo.storage.Transaction;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * The joined tanks of one tier, seen as a single storage. Each tank still holds its own share (that is what is saved,
 * dropped and rendered); the group fills the lowest layer with room first, spread evenly across the layer, and drains
 * the highest one first (gases the other way round). Only the layer that changes is touched, so a large tank costs
 * about as much as one layer.
 *
 * <p>Built once by a flood fill over loaded chunks and cached on every member. Joining, breaking, or a member's chunk
 * loading or unloading invalidates it; the next access rebuilds it.
 */
public final class TankGroup extends SnapshotParticipant<TankGroup.Totals> implements FluidStorage {
    private static final Direction[] DIRECTIONS = Direction.values();

    record Totals(FluidKey fluid, long amount) {
    }

    /** Members sorted by height. */
    private final TankBlockEntity[] members;
    /** Index of the first member of each layer, then {@code members.length}. */
    private final int[] layers;
    /** Capacity of the layers below each layer, then the total. */
    private final long[] below;
    private final long memberCapacity;
    private FluidKey fluid = FluidKey.BLANK;
    private long amount;
    /** Members holding a fluid other than {@link #fluid}; such a group is never redistributed. */
    private boolean mixed;
    /** Whether the layers fill in order, which lets insert and extract skip full and empty layers. */
    private boolean settled;
    private boolean valid = true;
    /** The settings its capacity comes from. */
    private final int revision = Settings.revision();

    private TankGroup(List<TankBlockEntity> found, long memberCapacity) {
        found.sort(Comparator.comparingInt(tank -> tank.getBlockPos().getY()));
        members = found.toArray(TankBlockEntity[]::new);
        this.memberCapacity = memberCapacity;
        IntArrayList starts = new IntArrayList();
        for (int i = 0; i < members.length; i++) {
            if (i == 0 || members[i].getBlockPos().getY() != members[i - 1].getBlockPos().getY()) starts.add(i);
        }
        starts.add(members.length);
        layers = starts.toIntArray();
        below = new long[layers.length];
        for (int layer = 0; layer < layers.length - 1; layer++) below[layer + 1] = below[layer] + size(layer) * memberCapacity;
        for (TankBlockEntity member : members) {
            member.group = this;
            if (member.fluid().isBlank() || member.amount() <= 0) continue;
            if (fluid.isBlank()) fluid = member.fluid();
            if (member.fluid().equals(fluid)) amount += member.amount();
            else mixed = true;
        }
    }

    static TankGroup build(TankBlockEntity origin) {
        Level level = origin.getLevel();
        Block block = origin.getBlockState().getBlock();
        List<TankBlockEntity> found = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<TankBlockEntity> queue = new ArrayDeque<>();
        seen.add(origin.getBlockPos().asLong());
        queue.add(origin);
        TankBlockEntity tank;
        while ((tank = queue.poll()) != null) {
            found.add(tank);
            BlockState state = tank.getBlockState();
            for (Direction direction : DIRECTIONS) {
                if (!state.getValue(TankBlock.side(direction))) continue;
                BlockPos next = tank.getBlockPos().relative(direction);
                if (!seen.add(next.asLong())) continue;
                TankBlockEntity neighbor = level == null ? null : loaded(level, next);
                if (neighbor != null && neighbor.getBlockState().getBlock() == block) queue.add(neighbor);
            }
        }
        return new TankGroup(found, ((TankBlock) block).capacity());
    }

    /** The tank at a position, only if its chunk is already loaded: building a group never loads chunks. */
    static @Nullable TankBlockEntity loaded(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk != null && chunk.getBlockEntity(pos) instanceof TankBlockEntity tank && !tank.isRemoved() ? tank : null;
    }

    boolean valid() {
        return valid && revision == Settings.revision();
    }

    void invalidate() {
        valid = false;
    }

    public int size() {
        return members.length;
    }

    public List<BlockPos> positions() {
        return Arrays.stream(members).map(TankBlockEntity::getBlockPos).toList();
    }

    /** Whether the fluid still finds room if each tank holds only that much. */
    public boolean fits(long memberCapacity) {
        return !mixed && amount <= memberCapacity * members.length;
    }

    private int size(int layer) {
        return layers[layer + 1] - layers[layer];
    }

    private static boolean gas(FluidKey fluid) {
        return FluidTraits.isGas(fluid);
    }

    /** Capacity of the layers that fill before this one. */
    private long before(int layer, boolean gas) {
        return gas ? below[below.length - 1] - below[layer + 1] : below[layer];
    }

    /**
     * Spreads the group's fluid over its layers in fill order, so joined tanks behave as one. Runs once per group, on
     * the server and outside transactions, writing only the tanks whose share changes. Waits while the group holds more than
     * it has room for, which happens after its capacity was lowered.
     */
    public void settle() {
        if (settled || !valid() || amount > getCapacity() || Transaction.isOpen() || !(members[0].getLevel() instanceof ServerLevel)) return;
        settled = true;
        if (mixed || fluid.isBlank()) return;
        boolean gas = gas(fluid);
        for (int layer = 0; layer < layers.length - 1; layer++) {
            long fill = Math.max(0L, Math.min(amount - before(layer, gas), size(layer) * memberCapacity));
            int count = size(layer);
            for (int i = 0; i < count; i++) {
                long share = fill / count + (i < fill % count ? 1 : 0);
                members[layers[layer] + i].set(share > 0 ? fluid : FluidKey.BLANK, share);
            }
        }
    }

    @Override
    public long insert(FluidKey resource, long maxAmount, Transaction transaction) {
        if (resource.isBlank() || !fluid.isBlank() && !fluid.equals(resource)) return 0;
        boolean gas = gas(resource);
        boolean ordered = settled && !mixed;
        long allowed = Math.min(maxAmount, getCapacity() - amount);
        long left = allowed;
        int count = layers.length - 1;
        for (int k = 0; k < count && left > 0; k++) {
            int layer = gas ? count - 1 - k : k;
            if (ordered && before(layer, gas) + size(layer) * memberCapacity <= amount) continue;
            left -= spread(layer, resource, left, transaction, true);
        }
        long moved = allowed - left;
        if (moved > 0) {
            updateSnapshots(transaction);
            fluid = resource;
            amount += moved;
        }
        return moved;
    }

    @Override
    public long extract(FluidKey resource, long maxAmount, Transaction transaction) {
        if (fluid.isBlank() || !fluid.equals(resource)) return 0;
        boolean gas = gas(resource);
        boolean ordered = settled && !mixed;
        long left = maxAmount;
        int count = layers.length - 1;
        for (int k = count - 1; k >= 0 && left > 0; k--) {
            int layer = gas ? count - 1 - k : k;
            if (ordered && before(layer, gas) >= amount) continue;
            left -= spread(layer, resource, left, transaction, false);
        }
        long moved = maxAmount - left;
        if (moved > 0) {
            updateSnapshots(transaction);
            amount -= moved;
            if (amount <= 0 && !mixed) fluid = FluidKey.BLANK;
        }
        return moved;
    }

    /** Moves up to {@code max} into or out of one layer, an even share per tank; a second pass takes up what is left. */
    private long spread(int layer, FluidKey resource, long max, Transaction transaction, boolean insert) {
        int from = layers[layer], to = layers[layer + 1];
        long left = max;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = from; i < to && left > 0; i++) {
                long share = Math.max(1, left / (to - i));
                SimpleFluidStorage storage = members[i].storage();
                left -= insert ? storage.insert(resource, share, transaction) : storage.extract(resource, share, transaction);
            }
        }
        return max - left;
    }

    @Override
    public FluidKey getResource() {
        return fluid;
    }

    @Override
    public long getAmount() {
        return amount;
    }

    @Override
    public long getCapacity() {
        return memberCapacity * members.length;
    }

    @Override
    protected Totals createSnapshot() {
        return new Totals(fluid, amount);
    }

    @Override
    protected void readSnapshot(Totals snapshot) {
        fluid = snapshot.fluid();
        amount = snapshot.amount();
    }
}
