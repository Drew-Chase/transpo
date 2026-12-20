package com.github.drewchase.fabric.transpo.bus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public record Face(ResourceKey<Level> dimension, BlockPos pos, Direction side) {
    public static Face ofBus(ResourceKey<Level> dimension, BlockPos bus, Direction direction) {
        return new Face(dimension, bus.relative(direction), direction.getOpposite());
    }

    public BlockPos bus() {
        return pos.relative(side);
    }

    public CompoundTag save() {
        CompoundTag tag = savePos(GlobalPos.of(dimension, pos));
        tag.putByte("side", (byte) side.get3DDataValue());
        return tag;
    }

    public static @Nullable Face load(CompoundTag tag) {
        GlobalPos pos = loadPos(tag);
        return pos == null ? null : new Face(pos.dimension(), pos.pos(), Direction.from3DDataValue(tag.getByte("side")));
    }

    public static CompoundTag savePos(GlobalPos pos) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", pos.dimension().location().toString());
        tag.putLong("pos", pos.pos().asLong());
        return tag;
    }

    public static @Nullable GlobalPos loadPos(CompoundTag tag) {
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        if (dimension == null || !tag.contains("pos")) return null;
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong("pos")));
    }
}
