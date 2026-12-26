package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.DebugBlockEntity;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.menu.DebugMenu;
import com.github.drewchase.fabric.transpo.platform.DataMenuProvider;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Makes or deletes energy, items and fluid, for testing. It has no recipe, no drop, and cannot be broken in survival. Only players in
 * creative mode and operators can set it, because it makes things out of nothing.
 */
public class DebugBlock extends ModBlock implements EntityBlock {
    public DebugBlock(Properties properties) {
        super(properties);
    }

    public static boolean mayUse(Player player) {
        return player.getAbilities().instabuild || Vanilla.operator(player);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DebugBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != TranspoRegistries.DEBUG_BLOCK_ENTITY) return null;
        return (world, pos, current, blockEntity) -> ((DebugBlockEntity) blockEntity).tick((ServerLevel) world, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && item.getBlock() instanceof TransferBusBlock) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (mayUse(player)) Menus.open(player, new MenuFactory(server, pos, getName()));
        else Vanilla.tell(player, Component.translatable("message.transpo.debug_block.denied").withStyle(ChatFormatting.RED));
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("block.transpo.debug_block.tooltip.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.debug_block.tooltip.creative").withStyle(ChatFormatting.DARK_GRAY));
    }

    private record MenuFactory(ServerLevel level, BlockPos pos, Component title) implements DataMenuProvider {
        @Override
        public @NotNull Component getDisplayName() {
            return title;
        }

        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeBlockPos(pos);
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new DebugMenu(syncId, level, pos, (ServerPlayer) player);
        }
    }
}
