package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.SavedItems;
import com.github.drewchase.fabric.transpo.compat.ModItem;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusFilter;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.platform.DataMenuProvider;
import com.github.drewchase.fabric.transpo.platform.Menus;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
//? if <1.21.2
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class FilterMeshItem extends ModItem {
    private static final int LISTED = 8;

    public FilterMeshItem(Properties properties) {
        super(properties);
    }

    public static void register() {
        Events.useBlock(FilterMeshItem::useOnBlock);
    }

    private static InteractionResult useOnBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof FilterMeshItem) || player.isSpectator()) return InteractionResult.PASS;
        if (player.isSecondaryUseActive() && level.getBlockState(hit.getBlockPos()).getBlock() instanceof TransferBusBlock) {
            if (level instanceof ServerLevel serverLevel) attach(serverLevel, hit.getBlockPos(), player, stack);
        } else {
            open(player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    private static void attach(ServerLevel level, BlockPos pos, Player player, ItemStack stack) {
        if (level.getBlockState(pos).getBlock() instanceof TransferBusBlock bus && !bus.kind().filterable()) {
            player.displayClientMessage(Component.translatable("message.transpo.filter.unsupported").withStyle(ChatFormatting.RED), true);
            return;
        }
        BusSystem system = BusSystem.get(level.getServer());
        system.verify(level, pos);
        if (!system.canUse(level, pos, player)) {
            BusSystem.deny(player);
            return;
        }
        BusFilter previous = system.setFilter(level, pos, new BusFilter(stack));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        if (previous != null && !player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(previous.mesh());
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 1);
        player.displayClientMessage(Component.translatable("message.transpo.filter.attached"), true);
    }

    private static void open(Player player, InteractionHand hand) {
        Menus.open(player, new MenuFactory(hand, player.getItemInHand(hand).getHoverName()));
    }

    @Override
    public @NotNull /*? if >=1.21.2 {*//*InteractionResult*//*?} else {*/InteractionResultHolder<ItemStack>/*?}*/ use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand) {
        open(player, hand);
        return Vanilla.used(player.getItemInHand(hand), level.isClientSide());
    }

    public static boolean allows(ItemStack stack) {
        return !StackData.custom(stack).getBoolean("Block");
    }

    public static List<Item> items(ItemStack stack) {
        List<Item> items = new ArrayList<>();
        for (Tag element : StackData.custom(stack).getList("Items", Tag.TAG_STRING)) {
            Item item = SavedItems.item(element.getAsString());
            if (item != Items.AIR) items.add(item);
        }
        return items;
    }

    public static void write(ItemStack stack, boolean allow, Collection<Item> items) {
        CompoundTag tag = StackData.custom(stack);
        tag.remove("Block");
        tag.remove("Items");
        if (!allow) tag.putBoolean("Block", true);
        ListTag list = new ListTag();
        for (Item item : items) list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
        if (!list.isEmpty()) tag.put("Items", list);
        StackData.setCustom(stack, tag);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        List<Item> items = items(stack);
        if (items.isEmpty()) {
            tooltip.add(Component.translatable("item.transpo.filter_mesh.empty").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable(allows(stack) ? "screen.transpo.filter.allow" : "screen.transpo.filter.block").withStyle(allows(stack) ? ChatFormatting.GREEN : ChatFormatting.RED));
            for (Item item : items.subList(0, Math.min(LISTED, items.size()))) tooltip.add(Component.literal("  ").append(Vanilla.name(item)).withStyle(ChatFormatting.GRAY));
            if (items.size() > LISTED) tooltip.add(Component.translatable("item.transpo.filter_mesh.more", items.size() - LISTED).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.transpo.filter_mesh.use").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.transpo.filter_mesh.attach").withStyle(ChatFormatting.DARK_GRAY));
    }

    private record MenuFactory(InteractionHand hand, Component title) implements DataMenuProvider {
        @Override
        public @NotNull Component getDisplayName() {
            return title;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeEnum(hand);
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new FilterMenu(syncId, inventory, hand);
        }
    }
}
