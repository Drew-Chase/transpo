package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.block.PumpBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.renderer.GameRenderer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashSet;
import java.util.Set;

@Environment(EnvType.CLIENT)
public final class PumpAreaRenderer {
    private static final Set<BlockPos> SHOWN = new HashSet<>();
    private static final float PREVIEW_ALPHA = 0.45F;
    private static final float HIDDEN_ALPHA = 0.6F;
    private static final double INSET = 0.002;

    private PumpAreaRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(PumpAreaRenderer::render);
        UseBlockCallback.EVENT.register(PumpAreaRenderer::use);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SHOWN.clear());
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
        SHOWN.removeIf(pos -> level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof PumpBlock));
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        PoseStack pose = context.matrixStack();
        Vec3 camera = context.camera().getPosition();
        BufferBuilder hidden = Tesselator.getInstance().getBuilder();
        hidden.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        drawAll(client, level, pose, hidden, camera, HIDDEN_ALPHA);
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.lineWidth(Math.max(2.5F, client.getWindow().getWidth() / 1920F * 2.5F));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(hidden.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.lineWidth(1F);
        drawAll(client, level, pose, buffers.getBuffer(RenderType.lines()), camera, 1F);
        buffers.endBatch(RenderType.lines());
    }

    private static void drawAll(Minecraft client, Level level, PoseStack pose, VertexConsumer lines, Vec3 camera, float alpha) {
        for (BlockPos pos : SHOWN) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof PumpBlock pump) draw(pose, lines, camera, pump, pos, state.getValue(PumpBlock.FACING), alpha);
        }
        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState looked = level.getBlockState(hit.getBlockPos());
            if (looked.getBlock() instanceof PumpBlock pump && !SHOWN.contains(hit.getBlockPos())) {
                draw(pose, lines, camera, pump, hit.getBlockPos(), looked.getValue(PumpBlock.FACING), alpha);
            } else if (client.player.getMainHandItem().getItem() instanceof BlockItem item && item.getBlock() instanceof PumpBlock pump) {
                BlockPos at = looked.canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
                draw(pose, lines, camera, pump, at, Direction.orderedByNearest(client.player)[0], alpha * PREVIEW_ALPHA);
            }
        }
    }

    private static void draw(PoseStack pose, VertexConsumer lines, Vec3 camera, PumpBlock pump, BlockPos pos, Direction facing, float alpha) {
        BoundingBox area = pump.area(pos, facing);
        Integer rgb = pump.tier().color().getColor();
        int color = rgb == null ? 0xFFFFFF : rgb;
        float red = (color >> 16 & 0xFF) / 255F;
        float green = (color >> 8 & 0xFF) / 255F;
        float blue = (color & 0xFF) / 255F;
        LevelRenderer.renderLineBox(pose, lines,
                area.minX() - camera.x + INSET, area.minY() - camera.y + INSET, area.minZ() - camera.z + INSET,
                area.maxX() + 1 - camera.x - INSET, area.maxY() + 1 - camera.y - INSET, area.maxZ() + 1 - camera.z - INSET,
                red, green, blue, alpha);
        LevelRenderer.renderLineBox(pose, lines,
                pos.getX() - camera.x - INSET, pos.getY() - camera.y - INSET, pos.getZ() - camera.z - INSET,
                pos.getX() + 1 - camera.x + INSET, pos.getY() + 1 - camera.y + INSET, pos.getZ() + 1 - camera.z + INSET,
                red, green, blue, alpha);
    }
}
