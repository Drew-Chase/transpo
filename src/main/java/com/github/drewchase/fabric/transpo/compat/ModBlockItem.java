package com.github.drewchase.fabric.transpo.compat;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
//? if >=1.20.5 {
/*import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
*///?}

/** The item of a block, with the methods of 1.20.1, see {@link ModBlock}. */
public class ModBlockItem extends BlockItem {
    public ModBlockItem(Block block, Properties properties) {
        super(block, properties);
    }
    //? if >=1.20.5 {

    /*public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendHoverText(stack, (Level) null, tooltip, flag);
    }
    *///?}
}
