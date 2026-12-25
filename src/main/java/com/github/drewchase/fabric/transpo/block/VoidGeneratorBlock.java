package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.ModBlock;
import com.github.drewchase.fabric.transpo.block.entity.VoidGeneratorBlockEntity;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.menu.VoidGeneratorMenu;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.Energy;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Destroys items for energy. Every item is worth the same, so only the number of items counts. */
public class VoidGeneratorBlock extends ModBlock implements EntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public VoidGeneratorBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(LIT, false));
    }

    /** Always enough for one item, whatever that is worth. */
    public static long capacity() {
        return Math.max(Settings.GENERATOR_CAPACITY.get(), Settings.GENERATOR_ENERGY.get());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VoidGeneratorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != TranspoRegistries.VOID_GENERATOR_BLOCK_ENTITY) return null;
        return (world, pos, current, blockEntity) -> ((VoidGeneratorBlockEntity) blockEntity).tick((ServerLevel) world, pos, current);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof BlockItem item && item.getBlock() instanceof TransferBusBlock) return InteractionResult.PASS;
        if (level.getBlockEntity(pos) instanceof VoidGeneratorBlockEntity generator && !level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider((syncId, inventory, viewer) -> new VoidGeneratorMenu(syncId, inventory, generator), getName()));
        }
        return Vanilla.success(level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("block.transpo.void_generator.tooltip.rate", Settings.GENERATOR_ENERGY.get()).withStyle(ChatFormatting.GRAY));
        var tag = StackData.block(stack);
        if (tag != null && tag.getLong("Energy") > 0) tooltip.add(Component.translatable("block.transpo.network_battery.tooltip.energy", EnergyTransferKind.energy(tag.getLong("Energy")), EnergyTransferKind.energy(capacity())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.void_generator.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
