package com.github.drewchase.fabric.transpo.compat;

import java.util.UUID;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.nbt.Tag;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
//? if <1.21.2
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Small methods that not every version of Minecraft has. */
public final class Vanilla {
    private Vanilla() {
    }

    /** Whether the player may use commands such as /gamemode. */
    public static boolean operator(Player player) {
        //? if >=1.21.11 {
        /*return player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        *///?} else
        return player.hasPermissions(2);
    }

    /** Whether the world runs on this player's computer. */
    public static boolean host(net.minecraft.server.level.ServerPlayer player) {
        net.minecraft.server.MinecraftServer server = player.server;
        return !server.isDedicatedServer() && server.isSingleplayerOwner(player./*? if >=1.21.9 {*//*nameAndId*//*?} else {*/getGameProfile/*?}*/());
    }

    /** The RGB color of a text color, or white if it only changes the style. */
    public static int rgb(net.minecraft.ChatFormatting format) {
        var color = net.minecraft.network.chat.TextColor.fromLegacyFormat(format);
        return color == null ? 0xFFFFFF : color.getValue();
    }

    /** Swings the arm on the client. */
    public static void swing(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        player.swing(hand/*? if >=26.3 {*//*, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false*//*?}*/);
    }

    /** Shows other players the swing. Before 26.3 the client tells the server itself. */
    public static void swung(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        //? if >=26.3
        /*player.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);*/
    }

    /** Puts a stack into the inventory, or drops what has no room. Only on the server. */
    public static void give(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack/*? if >=26.3 {*//*, net.minecraft.util.Prediction.SERVER_ONLY*//*?}*/);
    }

    /** Shows a message above the hotbar. */
    public static void tell(Player player, Component message) {
        //? if >=26.1 {
        /*player.sendOverlayMessage(message);
        *///?} else
        player.displayClientMessage(message, true);
    }

    /** What a click that worked returns. */
    public static InteractionResult success(boolean client) {
        //? if >=1.21.2 {
        /*return client ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        *///?} else
        return InteractionResult.sidedSuccess(client);
    }

    /** What using an item in the air returns if it worked. */
    public static /*? if >=1.21.2 {*//*InteractionResult*//*?} else {*/InteractionResultHolder<ItemStack>/*?}*/ used(ItemStack stack, boolean client) {
        //? if >=1.21.2 {
        /*return success(client);
        *///?} else
        return InteractionResultHolder.sidedSuccess(stack, client);
    }

    /** The direction that comes closest to this one. */
    public static Direction nearest(double x, double y, double z) {
        return Direction./*? if >=1.21.2 {*//*getApproximateNearest*//*?} else {*/getNearest/*?}*/(x, y, z);
    }

    /** The bucket with this fluid, or air if there is none. */
    public static Item bucket(net.minecraft.world.level.material.Fluid fluid) {
        return /*? if >=26.4 {*//*net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(fluid.getBucket())*//*?} else {*/fluid.getBucket()/*?}*/;
    }

    /** The name of an item, without what a stack of it adds. */
    public static Component name(Item item) {
        //? if >=26.1 {
        /*return new ItemStack(item).getItemName();
        *///?} else {
        return item./*? if >=1.21.2 {*//*getName*//*?} else {*/getDescription/*?}*/();
        //?}
    }

    /** The value of a text in NBT. */
    public static String text(Tag tag) {
        return tag./*? if >=1.21.5 {*//*asString().orElse("")*//*?} else {*/getAsString()/*?}*/;
    }

    /** The slot in the hotbar that the player has selected. */
    public static int selected(Inventory inventory) {
        return inventory./*? if >=1.21.5 {*//*getSelectedSlot()*//*?} else {*/selected/*?}*/;
    }

    public static Tag tag(UUID id) {
        //? if >=1.21.5 {
        /*return new net.minecraft.nbt.IntArrayTag(net.minecraft.core.UUIDUtil.uuidToIntArray(id));
        *///?} else
        return net.minecraft.nbt.NbtUtils.createUUID(id);
    }

    public static UUID uuid(Tag tag) {
        //? if >=1.21.5 {
        /*return net.minecraft.core.UUIDUtil.uuidFromIntArray(tag.asIntArray().orElseThrow());
        *///?} else
        return net.minecraft.nbt.NbtUtils.loadUUID(tag);
    }

    public static BlockPos blockAt(Vec3 point) {
        return new BlockPos(Mth.floor(point.x), Mth.floor(point.y), Mth.floor(point.z));
    }

    public static ItemStack single(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.setCount(1);
        return copy;
    }

    /** The translation key of something from another mod or a data pack, such as dimension.minecraft.the_nether. */
    public static String key(String kind, ResourceLocation id) {
        return kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    /** Whether the block entity still exists, close enough to a player who has its menu open. */
    public static boolean inReach(BlockEntity blockEntity, Player player) {
        Level level = blockEntity.getLevel();
        BlockPos pos = blockEntity.getBlockPos();
        return level != null && level.getBlockEntity(pos) == blockEntity && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }

    public static int clamp(int value, int least, int most) {
        return Math.max(least, Math.min(value, most));
    }

    public static float clamp(float value, float least, float most) {
        return Math.max(least, Math.min(value, most));
    }

    public static double clamp(double value, double least, double most) {
        return Math.max(least, Math.min(value, most));
    }
}
