package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
        ListTag networks = new ListTag();
        for (UUID network : path.networks()) networks.add(Vanilla.tag(network));
        ListTag controllers = new ListTag();
        for (RouteNode.Hop hop : path.controllers()) {
            CompoundTag controller = Face.savePos(hop.controller());
            if (hop.network() != null) controller.putUUID("network", hop.network());
            controllers.add(controller);
        }
        tag.put("networks", networks);
        tag.put("controllers", controllers);
        return tag;
    }

    public static <R> @Nullable Cargo<R> load(TransferKind<R> kind, CompoundTag tag) {
        R resource = kind.load(tag.getCompound("resource"));
        if (resource == null) return null;
        List<UUID> networks = new ArrayList<>();
        for (Tag network : tag.getList("networks", Tag.TAG_INT_ARRAY)) networks.add(Vanilla.uuid(network));
        List<RouteNode.Hop> controllers = new ArrayList<>();
        for (Tag element : tag.getList("controllers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            GlobalPos controller = Face.loadPos(entry);
            if (controller != null) controllers.add(new RouteNode.Hop(entry.hasUUID("network") ? entry.getUUID("network") : null, controller));
        }
        Face target = tag.contains("target") ? Face.load(tag.getCompound("target")) : null;
        Cargo<R> cargo = new Cargo<>(resource, tag.getLong("amount"), Direction.from3DDataValue(tag.getByte("side")), target, new RouteNode.Path(networks, controllers));
        cargo.due = tag.getLong("due");
        cargo.retries = tag.getInt("retries");
        return cargo;
    }
}
