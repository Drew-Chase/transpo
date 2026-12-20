package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.client.screen.Widgets;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConversionPreview;
import com.github.drewchase.fabric.transpo.network.BusPackets.ConvertBus;
import com.github.drewchase.fabric.transpo.network.BusPackets.PreviewConversion;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

@Environment(EnvType.CLIENT)
public final class ConversionHologram {
    private static final String KEY = "hologram.transpo.convert.";
    private static final int OPTIONS = 2;
    private static final int REFRESH_TICKS = 20;
    private static final int GAP = 14;
    private static final int PAD = 6;
    private static final int ROW = 14;
    private static final int HEADER = 20;
    private static final int MIN_WIDTH = 132;
    private static final int BACKGROUND = 0xE0101014;
    private static final int BORDER = 0xFF2C2C34;
    private static final int DIVIDER = 0xFF2C2C34;
    private static final int SELECTED = 0x28FFFFFF;
    private static final int KEY_FILL = 0xFF26262C;
    private static final int KEY_EDGE = 0xFF4A4A54;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int DIM = 0xFF9A9AA6;
    private static final int GOOD = 0xFF55FF55;
    private static final int SHORT = 0xFFFFAA00;
    private static final int DENIED = 0xFFFF5555;

    private static @Nullable BlockPos target;
    private static @Nullable TransferBusBlock held;
    private static @Nullable ConversionPreview preview;
    private static ItemStack from = ItemStack.EMPTY;
    private static ItemStack to = ItemStack.EMPTY;
    private static int option;
    private static int age;
    private static float cursor;
    private static boolean used;

    private ConversionHologram() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ConversionHologram::tick);
        HudRenderCallback.EVENT.register(ConversionHologram::render);
        UseBlockCallback.EVENT.register(ConversionHologram::use);
    }

    public static void show(ConversionPreview packet) {
        if (packet.pos().equals(target) && held != null && packet.tier() == held.tier().ordinal()) preview = packet;
    }

    public static boolean scroll(double amount) {
        if (target == null || amount == 0) return false;
        option = Math.floorMod(option - (int) Math.signum(amount), OPTIONS);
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
            cursor = 0;
            return;
        }
        if (!looking.equals(target) || block != held) {
            target = looking.immutable();
            held = block;
            preview = null;
            age = 0;
            to = new ItemStack(block);
        }
        from = new ItemStack(client.level.getBlockState(target).getBlock());
        if (age++ % REFRESH_TICKS == 0) BusNetworking.CHANNEL.clientHandle().send(new PreviewConversion(target));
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

    private static void render(GuiGraphics graphics, float delta) {
        Minecraft client = Minecraft.getInstance();
        if (target == null || held == null || from.isEmpty() || client.player == null || client.options.hideGui || client.screen != null) return;
        if (!(from.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof TransferBusBlock bus)) return;
        Font font = client.font;
        boolean upgrade = bus.tier().ordinal() < held.tier().ordinal();
        boolean denied = preview != null && !preview.allowed();
        boolean creative = client.player.getAbilities().instabuild;
        int owned = client.player.getInventory().countItem(to.getItem());
        int needed = option == 0 ? 1 : preview == null ? -1 : preview.line();
        boolean missing = needed > owned;

        Component title = Component.translatable(KEY + (upgrade ? "upgrade" : "downgrade")).withStyle(ChatFormatting.BOLD);
        Component tiers = Component.translatable(KEY + "tiers", bus.tier().level(), held.tier().level());
        Component single = Component.translatable(KEY + "single");
        Component line = Component.translatable(KEY + "line");
        String lineCount = preview == null ? "..." : Integer.toString(preview.line());
        Component inventory = Component.translatable(KEY + "inventory");
        String count = owned + " / " + (needed < 0 ? "..." : needed);
        Component nearest = Component.translatable(KEY + "nearest", owned);
        Component deniedText = Component.translatable(KEY + "denied");
        Component scroll = Component.translatable(KEY + "scroll");
        Component choose = Component.translatable(KEY + "choose");
        Component use = client.options.keyUse.getTranslatedKeyMessage();
        Component apply = Component.translatable(KEY + "apply");

        int hint = keyWidth(font, scroll) + 4 + font.width(choose) + 10 + keyWidth(font, use) + 4 + font.width(apply);
        int width = Math.max(MIN_WIDTH, 40 + Math.max(font.width(title), font.width(tiers)));
        if (denied) width = Math.max(width, 10 + font.width(deniedText));
        else {
            width = Math.max(width, hint);
            width = Math.max(width, font.width(line) + 24 + font.width(lineCount));
            if (!creative) width = Math.max(width, font.width(inventory) + 12 + font.width(count));
            if (!creative && missing && option == 1) width = Math.max(width, font.width(nearest));
        }
        width += 2 * PAD;
        boolean note = !denied && !creative && missing && option == 1;
        int body = denied ? 12 : OPTIONS * ROW + 4 + (creative ? 0 : ROW) + (note ? 10 : 0) + 6 + 14;
        int height = PAD + HEADER + 5 + body + PAD - 2;

        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        int x = screenWidth / 2 + GAP;
        if (x + width > screenWidth - 4) x = Math.max(4, Math.min(screenWidth / 2 - GAP - width, screenWidth - width - 4));
        int y = Mth.clamp(screenHeight / 2 - height / 2, 4, Math.max(4, screenHeight - height - 4));
        int accent = 0xFF000000 | (held.tier().color().getColor() == null ? 0xFFFFFF : held.tier().color().getColor());

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.fill(x, y, x + width, y + height, BACKGROUND);
        graphics.renderOutline(x - 1, y - 1, width + 2, height + 2, BORDER);
        graphics.fill(x, y, x + width, y + 1, accent);

        int left = x + PAD;
        int right = x + width - PAD;
        int top = y + PAD;
        graphics.renderItem(from, left, top + 1);
        graphics.drawString(font, "\u203A", left + 18, top + 5, DIM, false);
        graphics.renderItem(to, left + 22, top + 1);
        graphics.drawString(font, title, left + 44, top, TEXT, false);
        graphics.drawString(font, tiers, left + 44, top + 10, accent, false);
        top += HEADER + 2;
        graphics.fill(left, top, right, top + 1, DIVIDER);
        top += 4;

        if (denied) {
            Widgets.draw(graphics, Widgets.LOCK, left, top + 1);
            graphics.drawString(font, deniedText, left + 9, top, DENIED, false);
        } else {
            cursor = Mth.lerp(Math.min(1F, client.getDeltaFrameTime() * 0.6F), cursor, option * ROW);
            int selected = top + Math.round(cursor);
            graphics.fill(left - 2, selected, right + 2, selected + ROW, SELECTED);
            graphics.fill(left - 2, selected, left - 1, selected + ROW, accent);
            row(graphics, font, single, "1", left, right, top, option == 0);
            row(graphics, font, line, lineCount, left, right, top + ROW, option == 1);
            top += OPTIONS * ROW + 4;
            if (!creative) {
                graphics.drawString(font, inventory, left + 4, top + 3, DIM, false);
                graphics.drawString(font, count, right - 2 - font.width(count), top + 3, needed < 0 ? DIM : missing ? SHORT : GOOD, false);
                top += ROW;
                if (note) {
                    graphics.drawString(font, nearest, left + 4, top, SHORT, false);
                    top += 10;
                }
            }
            top += 2;
            graphics.fill(left, top, right, top + 1, DIVIDER);
            top += 4;
            int hx = left;
            hx = key(graphics, font, scroll, hx, top);
            graphics.drawString(font, choose, hx + 4, top + 2, DIM, false);
            hx += 4 + font.width(choose) + 10;
            hx = key(graphics, font, use, hx, top);
            graphics.drawString(font, apply, hx + 4, top + 2, DIM, false);
        }
        graphics.pose().popPose();
    }

    private static void row(GuiGraphics graphics, Font font, Component label, String value, int left, int right, int top, boolean selected) {
        graphics.drawString(font, label, left + 4, top + 3, selected ? TEXT : DIM, false);
        graphics.drawString(font, value, right - 2 - font.width(value), top + 3, selected ? TEXT : DIM, false);
    }

    private static int keyWidth(Font font, Component text) {
        return font.width(text) + 6;
    }

    private static int key(GuiGraphics graphics, Font font, Component text, int x, int y) {
        int width = keyWidth(font, text);
        graphics.fill(x, y - 1, x + width, y + 11, KEY_EDGE);
        graphics.fill(x + 1, y, x + width - 1, y + 10, KEY_FILL);
        graphics.drawString(font, text, x + 3, y + 1, TEXT, false);
        return x + width;
    }
}
