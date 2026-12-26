package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;


public final class Cargo<R> {
    final R resource;
    final Direction side;
    final RouteNode.Path path;
    @Nullable Face target;
    long amount;
    long due;
    /** Not saved, so what was on its way when the world was closed counts as sent long ago. */
    long sent;
    /** How long it was meant to take. Not saved either. */
    int way;
    int retries;
    boolean queued;
    /** Where it counts as on its way, while it has a target. */
    @Nullable Flow<R> flow;

    Cargo(R resource, long amount, Direction side, @Nullable Face target, RouteNode.Path path) {
        this.resource = resource;
        this.amount = amount;
        this.side = side;
        this.target = target;
        this.path = path;
    }

    Face source(Carrier carrier) {
        return Face.ofBus(carrier.level().dimension(), carrier.pos(), side);
    }

    /** The side it came in through. */
    public Direction side() {
        return side;
    }

    public boolean moving() {
        return target != null;
    }

    public R resource() {
        return resource;
    }

    public long amount() {
        return amount;
    }

    public CompoundTag save(TransferKind<R> kind) {
        CompoundTag tag = new CompoundTag();
        tag.put("resource", kind.save(resource));
        tag.putLong("amount", amount);
        tag.putLong("due", due);
        tag.putInt("retries", retries);
        tag.putByte("side", (byte) side.get3DDataValue());
        if (target != null) tag.put("target", target.save());
        path.save(tag);
        return tag;
    }

    public static <R> @Nullable Cargo<R> load(TransferKind<R> kind, CompoundTag tag) {
        R resource = kind.load(tag.getCompound("resource"));
        if (resource == null) return null;
        Face target = tag.contains("target") ? Face.load(tag.getCompound("target")) : null;
        Cargo<R> cargo = new Cargo<>(resource, tag.getLong("amount"), Direction.from3DDataValue(tag.getByte("side")), target, RouteNode.Path.load(tag));
        cargo.due = tag.getLong("due");
        cargo.retries = tag.getInt("retries");
        return cargo;
    }
}
