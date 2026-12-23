package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Draws the area a pump drains as a tinted volume: walls that glow towards their edges, a solid frame with heavier
 * corners, and a pulse that travels towards the pump. Parts behind blocks or water are drawn fainter.
 */
@Environment(EnvType.CLIENT)
public final class PumpAreaRenderer {
    private static final float PREVIEW_ALPHA = 0.6F;
    private static final float HIDDEN_ALPHA = 0.3F;
    private static final float OPEN_TICKS = 10F;

    private static final float WALL_ALPHA = 0.07F;
    private static final float GLOW_ALPHA = 0.34F;
    private static final double GLOW_WIDTH = 2.5;
    private static final float PULSE_ALPHA = 0.4F;
    private static final double PULSE_LENGTH = 10;
    private static final float EDGE_ALPHA = 0.55F;
    private static final double EDGE_WIDTH = 0.02;
    private static final double CORNER_WIDTH = 0.045;
    /** Largest corner half width per block of the shortest edge, so small boxes keep thin corners. */
    private static final double CORNER_RATIO = 0.018;
    private static final double CORNER_LENGTH = 4;
    /** Smallest half width per block of distance, so far edges stay visible. */
    private static final double FAR_WIDTH = 0.0012;
    private static final double INSET = 0.01;

    /** Pumps whose area was switched on. */
    private static final Set<BlockPos> SHOWN = new HashSet<>();
    /** How far each visible area has opened, from 0 to 1. */
    private static final Map<BlockPos, Float> OPEN = new HashMap<>();
    private static @Nullable ResourceKey<Level> dimension;

    // The box being drawn, relative to the camera and indexed by axis ordinal. Render thread only.
    private static final double[] MIN = new double[3];
    private static final double[] MAX = new double[3];
    private static final float[] POINT = new float[3];
    private static float red;
    private static float green;
    private static float blue;

    private PumpAreaRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(PumpAreaRenderer::render);
        UseBlockCallback.EVENT.register(PumpAreaRenderer::use);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(PumpAreaRenderer::clear));
    }

    private static void clear() {
        SHOWN.clear();
        OPEN.clear();
        dimension = null;
    }

    private static InteractionResult use(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide || hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!(level.getBlockState(hit.getBlockPos()).getBlock() instanceof PumpBlock pump)) return InteractionResult.PASS;
        BlockPos pos = hit.getBlockPos().immutable();
        boolean shown = !SHOWN.remove(pos) && SHOWN.add(pos);
        player.displayClientMessage(shown ? Component.translatable("message.transpo.pump.shown", pump.size()) : Component.translatable("message.transpo.pump.hidden"), true);
        return InteractionResult.PASS;
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null || client.player == null) return;
        if (level.dimension() != dimension) {
            clear();
            dimension = level.dimension();
        }

        BlockPos looked = null;
        BlockPos previewPos = null;
        PumpBlock preview = null;
        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = level.getBlockState(hit.getBlockPos());
            if (state.getBlock() instanceof PumpBlock) {
                looked = hit.getBlockPos();
            } else if (client.player.getMainHandItem().getItem() instanceof BlockItem item && item.getBlock() instanceof PumpBlock pump) {
                preview = pump;
                previewPos = state.canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
            }
        }
        update(level, looked, client.getDeltaFrameTime() / OPEN_TICKS);
        if (OPEN.isEmpty() && preview == null) return;

        Direction previewFacing = preview == null ? null : Direction.orderedByNearest(client.player)[0];
        Matrix4f pose = context.matrixStack().last().pose();
        Vec3 camera = context.camera().getPosition();
        long time = level.getGameTime();
        float delta = context.tickDelta();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-1F, -4F);
        for (int pass = 0; pass < 2; pass++) {
            boolean hidden = pass == 0;
            float alpha = hidden ? HIDDEN_ALPHA : 1F;
            RenderSystem.depthFunc(hidden ? GL11.GL_GREATER : GL11.GL_LEQUAL);
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Map.Entry<BlockPos, Float> entry : OPEN.entrySet()) {
                BlockState state = level.getBlockState(entry.getKey());
                if (!(state.getBlock() instanceof PumpBlock pump)) continue;
                float closed = 1F - entry.getValue();
                float open = 1F - closed * closed * closed;
                draw(buffer, pose, camera, pump, entry.getKey(), state.getValue(PumpBlock.FACING), open, alpha * open, time, delta);
            }
            if (preview != null) draw(buffer, pose, camera, preview, previewPos, previewFacing, 1F, alpha * PREVIEW_ALPHA, time, delta);
            BufferUploader.drawWithShader(buffer.end());
        }
        RenderSystem.polygonOffset(0F, 0F);
        RenderSystem.disablePolygonOffset();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    /** Opens the areas that should be visible, closes the others, and forgets pumps that are gone. */
    private static void update(Level level, @Nullable BlockPos looked, float step) {
        SHOWN.removeIf(pos -> level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof PumpBlock));
        for (BlockPos pos : SHOWN) OPEN.putIfAbsent(pos, 0F);
        if (looked != null) OPEN.putIfAbsent(looked.immutable(), 0F);
        for (Iterator<Map.Entry<BlockPos, Float>> entries = OPEN.entrySet().iterator(); entries.hasNext(); ) {
            Map.Entry<BlockPos, Float> entry = entries.next();
            BlockPos pos = entry.getKey();
            boolean visible = SHOWN.contains(pos) || pos.equals(looked);
            float open = Mth.clamp(entry.getValue() + (visible ? step : -step), 0F, 1F);
            if (!visible && (open <= 0F || !(level.getBlockState(pos).getBlock() instanceof PumpBlock))) entries.remove();
            else entry.setValue(open);
        }
    }

    private static void draw(BufferBuilder buffer, Matrix4f pose, Vec3 camera, PumpBlock pump, BlockPos pos, Direction facing, float open, float alpha, long time, float delta) {
        Integer rgb = pump.tier().color().getColor();
        int color = rgb == null ? 0xFFFFFF : rgb;
        red = (color >> 16 & 0xFF) / 255F;
        green = (color >> 8 & 0xFF) / 255F;
        blue = (color & 0xFF) / 255F;

        // Outlining the pump shows which one owns the area when it is behind blocks.
        box(camera, pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1, -INSET);
        frame(buffer, pose, 0F, alpha);

        BoundingBox area = pump.area(pos, facing);
        box(camera, area.minX(), area.minY(), area.minZ(), area.maxX() + 1, area.maxY() + 1, area.maxZ() + 1, INSET);
        int axis = facing.getAxis().ordinal();
        boolean positive = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double depth = (MAX[axis] - MIN[axis]) * open;
        if (positive) MAX[axis] = MIN[axis] + depth;
        else MIN[axis] = MAX[axis] - depth;

        for (int side = 0; side < 3; side++) {
            wall(buffer, pose, side, MIN[side], alpha);
            wall(buffer, pose, side, MAX[side], alpha);
        }
        pulse(buffer, pose, axis, positive, depth, alpha, time, delta);
        frame(buffer, pose, EDGE_ALPHA * alpha, alpha);
    }

    private static void box(Vec3 camera, double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double inset) {
        MIN[0] = minX - camera.x + inset;
        MIN[1] = minY - camera.y + inset;
        MIN[2] = minZ - camera.z + inset;
        MAX[0] = maxX - camera.x - inset;
        MAX[1] = maxY - camera.y - inset;
        MAX[2] = maxZ - camera.z - inset;
    }

    /** One side of the box: a faint fill that brightens towards its outline. */
    private static void wall(BufferBuilder buffer, Matrix4f pose, int axis, double at, float alpha) {
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        double glow = Math.min(GLOW_WIDTH, Math.min(MAX[u] - MIN[u], MAX[v] - MIN[v]) / 2);
        double u0 = MIN[u], u1 = u0 + glow, u3 = MAX[u], u2 = u3 - glow;
        double v0 = MIN[v], v1 = v0 + glow, v3 = MAX[v], v2 = v3 - glow;
        float in = WALL_ALPHA * alpha;
        float out = GLOW_ALPHA * alpha;
        quad(buffer, pose, axis, at, u1, v1, in, u2, v1, in, u2, v2, in, u1, v2, in);
        quad(buffer, pose, axis, at, u0, v0, out, u3, v0, out, u2, v1, in, u1, v1, in);
        quad(buffer, pose, axis, at, u0, v3, out, u3, v3, out, u2, v2, in, u1, v2, in);
        quad(buffer, pose, axis, at, u0, v0, out, u0, v3, out, u1, v2, in, u1, v1, in);
        quad(buffer, pose, axis, at, u3, v0, out, u3, v3, out, u2, v2, in, u2, v1, in);
    }

    /** A band of light on the walls that travels from the far end to the pump, the way the fluid goes. */
    private static void pulse(BufferBuilder buffer, Matrix4f pose, int axis, boolean positive, double depth, float alpha, long time, float delta) {
        int period = 40 + (int) (depth / 2);
        float progress = (time % period + delta) / period;
        double front = depth * (1 - progress);
        double back = Math.min(depth, front + Math.min(PULSE_LENGTH, depth * 0.4));
        float strength = PULSE_ALPHA * alpha * Mth.sin(progress * Mth.PI);
        double near = positive ? MIN[axis] + front : MAX[axis] - front;
        double far = positive ? MIN[axis] + back : MAX[axis] - back;
        for (int offset = 1; offset < 3; offset++) {
            int side = (axis + offset) % 3;
            int across = 3 - axis - side;
            boolean first = (side + 1) % 3 == axis;
            for (int end = 0; end < 2; end++) {
                double at = end == 0 ? MIN[side] : MAX[side];
                double a = MIN[across], b = MAX[across];
                if (first) quad(buffer, pose, side, at, near, a, strength, near, b, strength, far, b, 0F, far, a, 0F);
                else quad(buffer, pose, side, at, a, near, strength, b, near, strength, b, far, 0F, a, far, 0F);
            }
        }
    }

    /** The twelve edges as solid bars, with heavier bars reaching out from each corner. */
    private static void frame(BufferBuilder buffer, Matrix4f pose, float edge, float corner) {
        double heavy = Math.min(CORNER_WIDTH, CORNER_RATIO * Math.min(MAX[0] - MIN[0], Math.min(MAX[1] - MIN[1], MAX[2] - MIN[2])));
        double light = Math.min(EDGE_WIDTH, heavy * 0.6);
        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            double start = MIN[axis], end = MAX[axis];
            double length = Math.min(CORNER_LENGTH, (end - start) * 0.25);
            for (int index = 0; index < 4; index++) {
                double cu = (index & 1) == 0 ? MIN[u] : MAX[u];
                double cv = (index & 2) == 0 ? MIN[v] : MAX[v];
                double far = Math.sqrt(cu * cu + cv * cv);
                if (edge > 0F) bar(buffer, pose, axis, start + length, end - length, cu, cv, far, light, FAR_WIDTH, edge);
                bar(buffer, pose, axis, start, start + length, cu, cv, far, heavy, 2 * FAR_WIDTH, corner);
                bar(buffer, pose, axis, end - length, end, cu, cv, far, heavy, 2 * FAR_WIDTH, corner);
            }
        }
    }

    private static void bar(BufferBuilder buffer, Matrix4f pose, int axis, double start, double end, double cu, double cv, double far, double width, double scale, float alpha) {
        double s = Math.max(width, Math.sqrt(far * far + start * start) * scale);
        double e = Math.max(width, Math.sqrt(far * far + end * end) * scale);
        for (int side = 0; side < 4; side++) {
            int u0 = side == 0 || side == 3 ? -1 : 1;
            int v0 = side < 2 ? -1 : 1;
            int u1 = side < 2 ? 1 : -1;
            int v1 = side == 0 || side == 3 ? -1 : 1;
            vertex(buffer, pose, axis, start, cu + u0 * s, cv + v0 * s, alpha);
            vertex(buffer, pose, axis, end, cu + u0 * e, cv + v0 * e, alpha);
            vertex(buffer, pose, axis, end, cu + u1 * e, cv + v1 * e, alpha);
            vertex(buffer, pose, axis, start, cu + u1 * s, cv + v1 * s, alpha);
        }
    }

    private static void quad(BufferBuilder buffer, Matrix4f pose, int axis, double at, double u0, double v0, float a0, double u1, double v1, float a1, double u2, double v2, float a2, double u3, double v3, float a3) {
        vertex(buffer, pose, axis, at, u0, v0, a0);
        vertex(buffer, pose, axis, at, u1, v1, a1);
        vertex(buffer, pose, axis, at, u2, v2, a2);
        vertex(buffer, pose, axis, at, u3, v3, a3);
    }

    /** Adds a vertex at {@code at} on {@code axis}, and at {@code u} and {@code v} on the next two axes. */
    private static void vertex(BufferBuilder buffer, Matrix4f pose, int axis, double at, double u, double v, float alpha) {
        POINT[axis] = (float) at;
        POINT[(axis + 1) % 3] = (float) u;
        POINT[(axis + 2) % 3] = (float) v;
        buffer.vertex(pose, POINT[0], POINT[1], POINT[2]).color(red, green, blue, alpha).endVertex();
    }
}
