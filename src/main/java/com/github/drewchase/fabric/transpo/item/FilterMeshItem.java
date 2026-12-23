package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusFilter;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.menu.FilterMenu;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

public class FilterMeshItem extends Item {
    private static final int LISTED = 8;

    public FilterMeshItem(Properties properties) {
        super(properties);
    }

    public static void register() {
        UseBlockCallback.EVENT.register(FilterMeshItem::useOnBlock);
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
        if (player instanceof ServerPlayer) player.openMenu(new MenuFactory(hand, player.getItemInHand(hand).getHoverName()));
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand) {
        open(player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    public static boolean allows(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !tag.getBoolean("Block");
    }

    public static List<Item> items(ItemStack stack) {
        List<Item> items = new ArrayList<>();
        CompoundTag tag = stack.getTag();
        if (tag == null) return items;
        for (Tag element : tag.getList("Items", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            if (item != Items.AIR) items.add(item);
        }
        return items;
    }

    public static void write(ItemStack stack, boolean allow, Collection<Item> items) {
        stack.removeTagKey("Block");
        stack.removeTagKey("Items");
        if (!allow) stack.getOrCreateTag().putBoolean("Block", true);
        if (items.isEmpty()) return;
        ListTag list = new ListTag();
        for (Item item : items) list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString()));
        stack.getOrCreateTag().put("Items", list);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        List<Item> items = items(stack);
        if (items.isEmpty()) {
            tooltip.add(Component.translatable("item.transpo.filter_mesh.empty").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable(allows(stack) ? "screen.transpo.filter.allow" : "screen.transpo.filter.block").withStyle(allows(stack) ? ChatFormatting.GREEN : ChatFormatting.RED));
            for (Item item : items.subList(0, Math.min(LISTED, items.size()))) tooltip.add(Component.literal("  ").append(item.getDescription()).withStyle(ChatFormatting.GRAY));
            if (items.size() > LISTED) tooltip.add(Component.translatable("item.transpo.filter_mesh.more", items.size() - LISTED).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.transpo.filter_mesh.use").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.transpo.filter_mesh.attach").withStyle(ChatFormatting.DARK_GRAY));
    }

    private record MenuFactory(InteractionHand hand, Component title) implements ExtendedScreenHandlerFactory {
        @Override
        public @NotNull Component getDisplayName() {
            return title;
        }

        @Override
        public void writeScreenOpeningData(ServerPlayer player, FriendlyByteBuf buffer) {
            buffer.writeEnum(hand);
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new FilterMenu(syncId, inventory, hand);
        }
    }
}
