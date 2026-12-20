package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class TransferBusBlockEntity extends BlockEntity {
    private final TransferKind<?> kind;
    private final List<Cargo<?>> held = new ArrayList<>();
    private final ListTag unreadable = new ListTag();

    public TransferBusBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.TRANSFER_BUS_BLOCK_ENTITY, pos, state);
        this.kind = ((TransferBusBlock) state.getBlock()).kind();
    }

    public TransferKind<?> kind() {
        return kind;
    }

    @SuppressWarnings("unchecked")
    public <R> List<Cargo<R>> held(TransferKind<R> kind) {
        if (kind != this.kind) throw new IllegalArgumentException("Bus holds a different kind of resource");
        return (List<Cargo<R>>) (List<?>) held;
    }

    public void heldChanged() {
        if (level != null) level.blockEntityChanged(worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = unreadable.copy();
        save(kind, list);
        if (!list.isEmpty()) tag.put("Held", list);
    }

    private <R> void save(TransferKind<R> kind, ListTag list) {
        for (Cargo<R> cargo : held(kind)) list.add(cargo.save(kind));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        held.clear();
        unreadable.clear();
        for (Tag element : tag.getList("Held", Tag.TAG_COMPOUND)) {
            Cargo<?> cargo = Cargo.load(kind, (CompoundTag) element);
            if (cargo == null) unreadable.add(element);
            else held.add(cargo);
        }
    }
}
