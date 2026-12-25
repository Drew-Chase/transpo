package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.block.EntityPortalBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalControllerBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalPartBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalPowerModuleBlock;
import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Looks for a frame around a portal controller, and explains what is wrong with one that is not finished. */
public final class PortalFinder {
    private static final int MAX_PARTS = 4 * PortalShape.LARGEST + 64;
    private static final Direction.Axis[] AXES = Direction.Axis.values();

    private PortalFinder() {
    }

    /** Whether a block can be part of a frame. Network controllers count if they carry energy. */
    public static boolean isPart(BlockState state) {
        return state.getBlock() instanceof EntityPortalPartBlock || isNetwork(state);
    }

    private static boolean isNetwork(BlockState state) {
        return state.getBlock() instanceof NetworkPort port && port.types().contains(TransferType.ENERGY);
    }

    private static boolean isOpen(BlockState state) {
        return state.isAir() || state.getBlock() instanceof EntityPortalBlock;
    }

    private static @Nullable BlockState state(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos) {
        BlockState state = state(level, pos);
        return state != null && isOpen(state);
    }

    /** Tries every opening the controller could border, in each orientation. A controller in a corner touches it diagonally. */
    public static @Nullable PortalShape find(ServerLevel level, BlockPos controller) {
        for (Direction.Axis axis : AXES) {
            PortalShape probe = new PortalShape(axis, controller, 1, 1, controller, null, null);
            for (int u = -1; u <= 1; u++) {
                for (int v = -1; v <= 1; v++) {
                    PortalShape shape = u == 0 && v == 0 ? null : measure(level, probe, probe.cell(u, v));
                    if (shape != null) return shape;
                }
            }
        }
        return null;
    }

    private static @Nullable PortalShape measure(ServerLevel level, PortalShape probe, BlockPos start) {
        if (!isOpen(level, start)) return null;
        int back = run(level, start, probe.across().getOpposite());
        int down = run(level, start, probe.along().getOpposite());
        if (back < 0 || down < 0) return null;
        BlockPos min = start.relative(probe.across(), -back).relative(probe.along(), -down);
        int width = run(level, min, probe.across()) + 1;
        int height = run(level, min, probe.along()) + 1;
        if (width < 1 || height < 1) return null;
        return check(level, new PortalShape(probe.axis(), min, width, height, probe.controller(), null, null));
    }

    /** How many open blocks follow, or -1 if there are more than fit in a portal. */
    private static int run(ServerLevel level, BlockPos start, Direction direction) {
        int length = 0;
        while (isOpen(level, start.relative(direction, length + 1))) {
            if (++length >= Settings.PORTAL_SIZE.get()) return -1;
        }
        return length;
    }

    /** The shape with its parts as they are now, or null if it is not a complete portal. */
    static @Nullable PortalShape check(ServerLevel level, PortalShape shape) {
        if (shape.axis() != Direction.Axis.Y && shape.height() < 2) return null;
        for (BlockPos pos : shape.opening()) {
            if (!isOpen(level, pos)) return null;
        }
        Parts parts = new Parts();
        for (BlockPos pos : shape.frame()) {
            BlockState state = state(level, pos);
            if (state == null || !isPart(state)) return null;
            parts.add(state, pos);
        }
        if (parts.problem() != null || !shape.controller().equals(parts.controller)) return null;
        return new PortalShape(shape.axis(), shape.min(), shape.width(), shape.height(), shape.controller(), parts.module, parts.network);
    }

    /** Whether every chunk the portal touches is loaded, so {@link #check} can be trusted. */
    static boolean loaded(ServerLevel level, PortalShape shape) {
        BlockPos from = shape.cell(-1, -1);
        BlockPos to = shape.cell(shape.width(), shape.height());
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
            for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    /** What keeps the connected parts around a block from being a portal. Works on the box they fill. */
    public static Component diagnose(ServerLevel level, BlockPos start) {
        Set<BlockPos> found = new LinkedHashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        found.add(start.immutable());
        open.add(start.immutable());
        Parts parts = new Parts();
        BlockPos.MutableBlockPos min = start.mutable();
        BlockPos.MutableBlockPos max = start.mutable();
        while (!open.isEmpty() && found.size() < MAX_PARTS) {
            BlockPos pos = open.poll();
            parts.add(level.getBlockState(pos), pos);
            min.set(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
            max.set(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                BlockState state = state(level, next);
                if (state != null && isPart(state) && !found.contains(next)) {
                    found.add(next.immutable());
                    open.add(next.immutable());
                }
            }
        }
        int[] size = {max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1};
        int flat = 0;
        Direction.Axis axis = null;
        for (Direction.Axis candidate : AXES) {
            if (size[candidate.ordinal()] != 1) continue;
            flat++;
            axis = candidate;
        }
        if (flat == 0) return problem("not_flat");
        if (flat > 1) return parts.controller == null ? problem("no_controller") : problem("not_closed");
        PortalShape box = new PortalShape(axis, min.immutable(), 1, 1, start, null, null);
        int width = size[box.across().getAxis().ordinal()] - 2;
        int height = size[box.along().getAxis().ordinal()] - 2;
        int most = Settings.PORTAL_SIZE.asInt();
        if (width > most || height > most) return problem("too_large", most);
        if (width < 1 || height < (axis == Direction.Axis.Y ? 1 : 2)) return problem("too_small");
        PortalShape shape = new PortalShape(axis, box.cell(1, 1), width, height, start, null, null);
        List<BlockPos> missing = shape.frame().stream().filter(pos -> !isPart(level.getBlockState(pos))).toList();
        if (!missing.isEmpty()) return problem(missing.size() == 1 ? "missing.one" : "missing", missing.size(), missing.get(0).toShortString());
        for (BlockPos pos : shape.opening()) {
            if (!isOpen(level.getBlockState(pos))) return problem("blocked", pos.toShortString());
        }
        String problem = parts.problem();
        return problem(problem == null ? "not_closed" : problem);
    }

    private static Component problem(String key, Object... args) {
        return Component.translatable("message.transpo.portal." + key, args);
    }

    /** Counts the special parts of a frame. */
    private static final class Parts {
        private @Nullable BlockPos controller;
        private @Nullable BlockPos module;
        private @Nullable BlockPos network;
        private int controllers;
        private int modules;
        private int networks;

        private void add(BlockState state, BlockPos pos) {
            if (state.getBlock() instanceof EntityPortalControllerBlock) {
                controllers++;
                controller = pos;
            } else if (state.getBlock() instanceof EntityPortalPowerModuleBlock) {
                modules++;
                module = pos;
            } else if (isNetwork(state)) {
                networks++;
                network = pos;
            }
        }

        private @Nullable String problem() {
            if (controllers == 0) return "no_controller";
            if (controllers > 1) return "two_controllers";
            if (modules > 1) return "two_modules";
            if (networks > 1) return "two_networks";
            return modules + networks == 0 ? "no_power" : null;
        }
    }
}
