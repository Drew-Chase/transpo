package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Links one item, one fluid and one energy network, each with its own direction and order. */
public class UniversalControllerBlock extends ControllerBlock {
    public static final List<TransferType> TYPES = List.of(TransferType.ITEM, TransferType.FLUID, TransferType.ENERGY);
    private static final Map<TransferType, EnumProperty<ControllerMode>> MODES = new EnumMap<>(TransferType.class);

    static {
        for (TransferType type : TYPES) MODES.put(type, EnumProperty.create(type.id() + "_mode", ControllerMode.class));
    }

    public UniversalControllerBlock(Properties properties) {
        super(properties, TYPES);
        BlockState state = getStateDefinition().any();
        for (EnumProperty<ControllerMode> mode : MODES.values()) state = state.setValue(mode, ControllerMode.INPUT);
        registerDefaultState(state);
    }

    @Override
    public @Nullable ControllerMode mode(BlockState state, TransferType type) {
        EnumProperty<ControllerMode> mode = MODES.get(type);
        return mode == null ? null : state.getValue(mode);
    }

    @Override
    public BlockState withMode(BlockState state, TransferType type, ControllerMode mode) {
        EnumProperty<ControllerMode> property = MODES.get(type);
        return property == null ? state : state.setValue(property, mode);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        MODES.values().forEach(builder::add);
    }
}
