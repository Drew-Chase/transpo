package com.github.drewchase.fabric.transpo.portal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A complete frame: the opening, which is what {@code min}, {@code width} and {@code height} measure, and its special parts.
 * The axis is the one entities cross, so a flat portal has the axis Y.
 */
public record PortalShape(Direction.Axis axis, BlockPos min, int width, int height, BlockPos controller, @Nullable BlockPos module, @Nullable BlockPos network) {
    /** No setting allows more. What a save holds is only checked against this, so a lower setting closes no portal. */
    public static final int LARGEST = 64;

    public Direction across() {
        return axis == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    public Direction along() {
        return axis == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
    }

    /** A cell counted from the first one of the opening. The frame is at -1 and at the size. */
    public BlockPos cell(int across, int along) {
        return min.relative(across(), across).relative(along(), along);
    }

    public List<BlockPos> opening() {
        List<BlockPos> cells = new ArrayList<>(width * height);
        for (int u = 0; u < width; u++) {
            for (int v = 0; v < height; v++) cells.add(cell(u, v));
        }
        return cells;
    }

    /** Every block of the frame. A portal needs them all, corners included, which come last. */
    public List<BlockPos> frame() {
        List<BlockPos> cells = new ArrayList<>(2 * (width + height) + 4);
        for (int u = 0; u < width; u++) {
            cells.add(cell(u, -1));
            cells.add(cell(u, height));
        }
        for (int v = 0; v < height; v++) {
            cells.add(cell(-1, v));
            cells.add(cell(width, v));
        }
        cells.addAll(List.of(cell(-1, -1), cell(width, -1), cell(-1, height), cell(width, height)));
        return cells;
    }

    /** Whether a position lies on the frame. */
    public boolean isFrame(BlockPos pos) {
        BlockPos offset = pos.subtract(min);
        int u = offset.get(across().getAxis());
        int v = offset.get(along().getAxis());
        if (offset.get(axis) != 0 || u < -1 || v < -1 || u > width || v > height) return false;
        return u == -1 || v == -1 || u == width || v == height;
    }

    public AABB bounds() {
        return new AABB(min).minmax(new AABB(cell(width - 1, height - 1)));
    }

    public Vec3 center() {
        return bounds().getCenter();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("axis", axis.getName());
        tag.putLong("min", min.asLong());
        tag.putInt("width", width);
        tag.putInt("height", height);
        if (module != null) tag.putLong("module", module.asLong());
        if (network != null) tag.putLong("network", network.asLong());
        return tag;
    }

    public static @Nullable PortalShape load(CompoundTag tag, BlockPos controller) {
        Direction.Axis axis = Direction.Axis.byName(tag.getString("axis"));
        int width = tag.getInt("width");
        int height = tag.getInt("height");
        if (axis == null || width < 1 || height < 1 || width > LARGEST || height > LARGEST) return null;
        return new PortalShape(axis, BlockPos.of(tag.getLong("min")), width, height, controller,
                tag.contains("module") ? BlockPos.of(tag.getLong("module")) : null,
                tag.contains("network") ? BlockPos.of(tag.getLong("network")) : null);
    }
}
