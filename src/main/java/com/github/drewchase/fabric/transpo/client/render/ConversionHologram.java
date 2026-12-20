package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConversionPreview;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConvertBus;
import com.github.drewchase.fabric.transpo.network.BusPackets.PreviewConversion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class ConversionHologram {
    private static final String KEY = "hologram.transpo.convert.";
    private static final int OPTIONS = 2;
    private static final int REFRESH_TICKS = 20;
    private static final int LINE_HEIGHT = 11;
    private static final int BACKGROUND = 0xB0101418;
    private static final float SCALE = 0.0125F;

    private static @Nullable BlockPos target;
    private static @Nullable TransferBusBlock held;
    private static @Nullable ConversionPreview preview;
    private static List<Component> lines = List.of();
    private static int option;
    private static int age;
    private static boolean used;

    private ConversionHologram() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ConversionHologram::tick);
        WorldRenderEvents.LAST.register(ConversionHologram::render);
        UseBlockCallback.EVENT.register(ConversionHologram::use);
    }

    public static void show(ConversionPreview packet) {
        if (packet.pos().equals(target) && held != null && packet.tier() == held.tier().ordinal()) preview = packet;
    }

    public static boolean scroll(double amount) {
        if (target == null || amount == 0) return false;
        option = Math.floorMod(option - (int) Math.signum(amount), OPTIONS);
        refreshLines(Minecraft.getInstance());
        return true;
    }

    private static @Nullable TransferBusBlock convertible(Player player, Level level, BlockPos pos) {
        if (!player.isShiftKeyDown() || player.isSpectator()) return null;
        if (!(player.getMainHandItem().getItem() instanceof BlockItem item) || !(item.getBlock() instanceof TransferBusBlock block)) return null;
        return level.getBlockState(pos).getBlock() instanceof TransferBusBlock bus && bus.kind() == block.kind() && bus.tier() != block.tier() ? block : null;
    }

    private static void tick(Minecraft client) {
        if (!client.options.keyUse.isDown()) used = false;
        BlockPos looking = client.player != null && client.screen == null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
        TransferBusBlock block = looking == null ? null : convertible(client.player, client.level, looking);
        if (block == null) {
            target = null;
            held = null;
            preview = null;
            option = 0;
            return;
        }
        if (!looking.equals(target) || block != held) {
            target = looking.immutable();
            held = block;
            preview = null;
            age = 0;
        }
        if (age++ % REFRESH_TICKS == 0) BusNetworking.CHANNEL.clientHandle().send(new PreviewConversion(target));
        refreshLines(client);
    }

    private static InteractionResult use(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) return InteractionResult.PASS;
        boolean converting = hand == InteractionHand.MAIN_HAND && convertible(player, level, hit.getBlockPos()) != null;
        if (!converting) return used ? InteractionResult.FAIL : InteractionResult.PASS;
        if (!used) {
            used = true;
            player.swing(hand);
            BusNetworking.CHANNEL.clientHandle().send(new ConvertBus(hit.getBlockPos(), hit.getBlockPos().equals(target) && option == 1));
        }
        return InteractionResult.FAIL;
    }

    private static void refreshLines(Minecraft client) {
        if (target == null || held == null || client.player == null || !(client.level.getBlockState(target).getBlock() instanceof TransferBusBlock bus)) return;
        int tier = held.tier().level();
        List<Component> built = new ArrayList<>();
        built.add(Component.translatable(KEY + (bus.tier().ordinal() < held.tier().ordinal() ? "upgrade" : "downgrade"), tier).withStyle(held.tier().color(), ChatFormatting.BOLD));
        if (preview != null && !preview.allowed()) {
            built.add(Component.translatable("message.transpo.private").withStyle(ChatFormatting.RED));
        } else {
            built.add(option(0, Component.translatable(KEY + "single")));
            built.add(option(1, preview == null ? Component.translatable(KEY + "counting") : Component.translatable(KEY + "line", preview.line())));
            if (!client.player.getAbilities().instabuild) {
                int owned = client.player.getInventory().countItem(held.asItem());
                int needed = option == 0 || preview == null ? 1 : preview.line();
                built.add(Component.translatable(KEY + (owned < needed ? "short" : "owned"), owned, needed).withStyle(owned < needed ? ChatFormatting.GOLD : ChatFormatting.GREEN));
            }
            built.add(Component.translatable(KEY + "hint").withStyle(ChatFormatting.GRAY));
        }
        lines = built;
    }

    private static Component option(int index, Component text) {
        return Component.literal(index == option ? "> " : "  ").append(text).withStyle(index == option ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (target == null || lines.isEmpty() || client.options.hideGui) return;
        Vec3 camera = context.camera().getPosition();
        Vec3 anchor = target.getCenter();
        Vec3 offset = camera.subtract(anchor);
        Vec3 position = anchor.add(offset.normalize().scale(Math.min(0.9, offset.length() * 0.5))).subtract(camera);
        float scale = SCALE * (float) Mth.clamp(position.length() / 2.5, 0.25, 1.5);
        PoseStack pose = context.matrixStack();
        pose.pushPose();
        pose.translate(position.x, position.y, position.z);
        pose.mulPose(context.camera().rotation());
        pose.scale(-scale, -scale, scale);
        Font font = client.font;
        int width = 0;
        for (Component line : lines) width = Math.max(width, font.width(line));
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        var matrix = pose.last().pose();
        float left = -width / 2F;
        float top = -lines.size() * LINE_HEIGHT / 2F;
        var background = buffers.getBuffer(RenderType.textBackgroundSeeThrough());
        background.vertex(matrix, left - 4, top - 4, 0.01F).color(BACKGROUND).uv2(LightTexture.FULL_BRIGHT).endVertex();
        background.vertex(matrix, left - 4, top + lines.size() * LINE_HEIGHT + 3, 0.01F).color(BACKGROUND).uv2(LightTexture.FULL_BRIGHT).endVertex();
        background.vertex(matrix, left + width + 4, top + lines.size() * LINE_HEIGHT + 3, 0.01F).color(BACKGROUND).uv2(LightTexture.FULL_BRIGHT).endVertex();
        background.vertex(matrix, left + width + 4, top - 4, 0.01F).color(BACKGROUND).uv2(LightTexture.FULL_BRIGHT).endVertex();
        buffers.endBatch();
        for (int i = 0; i < lines.size(); i++) {
            font.drawInBatch(lines.get(i), left, top + i * LINE_HEIGHT, 0xFFFFFFFF, false, matrix, buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        }
        buffers.endBatch();
        pose.popPose();
    }
}
