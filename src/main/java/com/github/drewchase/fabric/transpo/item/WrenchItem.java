package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.ModItem;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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

/** Changes the sides of buses and cables, connects pipes of other mods to controllers, and picks up any Transpo block with everything in it while sneaking. */
public class WrenchItem extends ModItem {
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
        Direction face = context.getClickedFace();
        boolean controller = state.getBlock() instanceof ControllerBlock && BusSystem.isForeign(level.getBlockState(pos.relative(face)));
        // What a player in survival cannot break, the wrench does not break either.
        if (pickUp && state.getDestroySpeed(level, pos) < 0 && !player.getAbilities().instabuild) return InteractionResult.PASS;
        if (pickUp ? !isTranspo(state) : !(state.getBlock() instanceof TransferBusBlock) && !controller) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (!server.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (pickUp) return pickUp(server, pos, state, player) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        BusSystem system = BusSystem.get(server.getServer());
        if (controller) return cycle(system, server, pos, (ControllerBlock) state.getBlock(), face, player) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        system.verify(server, pos);
        if (!system.canUse(server, pos, player)) {
            BusSystem.deny(player);
            return InteractionResult.FAIL;
        }
        Vanilla.tell(player, ((TransferBusBlock) state.getBlock()).cycle(server, pos, state, context.getClickLocation(), face));
        return InteractionResult.CONSUME;
    }

    /** Connects the pipe of another mod beside a controller, or keeps it out. Next to anything else, the controller opens as always. */
    private static boolean cycle(BusSystem system, ServerLevel level, BlockPos pos, ControllerBlock block, Direction side, Player player) {
        List<TransferType> types = system.pipes(level, pos, block, side);
        if (types.isEmpty()) {
            block.open(level, pos, player);
            return true;
        }
        // A universal controller can be linked to networks of several players.
        types.removeIf(type -> !system.canUseController(level, pos, type, player));
        if (types.isEmpty()) return BusSystem.deny(player);
        boolean on = types.stream().noneMatch(type -> system.connects(level, pos, side, type));
        system.allow(level, pos, types, side, player, on);
        level.playSound(null, pos, SoundEvents.SPYGLASS_USE, SoundSource.BLOCKS, 1, 1.4F);
        Component state = Component.translatable("message.transpo.wrench." + (on ? "allowed" : "refused")).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        Vanilla.tell(player, Component.translatable("message.transpo.wrench.side", Component.translatable("screen.transpo.transfer_bus.side." + side.getSerializedName()), level.getBlockState(pos.relative(side)).getBlock().getName(), state));
        return true;
    }

    private static boolean isTranspo(BlockState state) {
        return state.getBlock().asItem() != Items.AIR && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Transpo.MOD_ID);
    }

    /** Breaks the block as a player would, so protection mods can refuse, but hands over the drops. The loot table keeps the contents. */
    private static boolean pickUp(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!Events.mayBreak(level, player, pos, state)) return false;
        List<ItemStack> drops = Block.getDrops(state, level, pos, blockEntity, player, player.getMainHandItem());
        if (!level.removeBlock(pos, false)) return false;
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        Events.broken(level, player, pos, state, blockEntity);
        for (ItemStack drop : drops) Vanilla.give(player, drop);
        return true;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.transpo.wrench.tooltip.cycle").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.transpo.wrench.tooltip.controller").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.transpo.wrench.tooltip.pick_up").withStyle(ChatFormatting.GRAY));
    }
}
