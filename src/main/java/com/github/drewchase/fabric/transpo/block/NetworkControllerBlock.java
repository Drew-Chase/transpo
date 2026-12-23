package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Links one type of network. */
public class NetworkControllerBlock extends ControllerBlock {
    public static final EnumProperty<ControllerMode> MODE = EnumProperty.create("mode", ControllerMode.class);

    private final TransferType type;

    public NetworkControllerBlock(Properties properties, TransferType type) {
        super(properties, List.of(type));
        this.type = type;
        registerDefaultState(getStateDefinition().any().setValue(MODE, ControllerMode.INPUT));
    }

    public TransferType type() {
        return type;
    }

    @Override
    public @Nullable ControllerMode mode(BlockState state, TransferType type) {
        return type == this.type ? state.getValue(MODE) : null;
    }

    @Override
    public BlockState withMode(BlockState state, TransferType type, ControllerMode mode) {
        return type == this.type ? state.setValue(MODE, mode) : state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE);
    }
}
