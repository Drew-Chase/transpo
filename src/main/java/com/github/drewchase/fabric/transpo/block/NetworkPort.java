package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A block that buses connect to and that links to one network for each of its types. */
public interface NetworkPort {
    List<TransferType> types();

    /** The direction of one type, or null if the block does not carry it. */
    @Nullable ControllerMode mode(BlockState state, TransferType type);

    BlockState withMode(BlockState state, TransferType type, ControllerMode mode);

    /** The direction a bus of this type sees on the block, or null if it does not connect. */
    static @Nullable ControllerMode modeOf(BlockState state, TransferType type) {
        return state.getBlock() instanceof NetworkPort port ? port.mode(state, type) : null;
    }
}
