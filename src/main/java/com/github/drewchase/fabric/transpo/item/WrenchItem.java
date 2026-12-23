package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Changes the sides of buses and cables, and picks up any Transpo block with everything in it while sneaking. */
public class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public @NotNull InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        if (player == null || !player.mayBuild()) return InteractionResult.PASS;
        boolean pickUp = player.isSecondaryUseActive();
        if (pickUp ? !isTranspo(state) : !(state.getBlock() instanceof TransferBusBlock)) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (!server.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (pickUp) return pickUp(server, pos, state, player) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        BusSystem system = BusSystem.get(server.getServer());
        system.verify(server, pos);
        if (!system.canUse(server, pos, player)) {
            BusSystem.deny(player);
            return InteractionResult.FAIL;
        }
        player.displayClientMessage(((TransferBusBlock) state.getBlock()).cycle(server, pos, state, context.getClickLocation(), context.getClickedFace()), true);
        return InteractionResult.CONSUME;
    }

    private static boolean isTranspo(BlockState state) {
        return state.getBlock().asItem() != Items.AIR && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Transpo.MOD_ID);
    }

    /** Breaks the block as a player would, so protection mods can refuse, but hands over the drops. The loot table keeps the contents. */
    private static boolean pickUp(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, blockEntity)) {
            PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, blockEntity);
            return false;
        }
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, player, player.getMainHandItem());
        if (!level.removeBlock(pos, false)) return false;
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, blockEntity);
        for (ItemStack drop : drops) player.getInventory().placeItemBackInInventory(drop);
        return true;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.transpo.wrench.tooltip.cycle").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.transpo.wrench.tooltip.pick_up").withStyle(ChatFormatting.GRAY));
    }
}
