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

    //? if >=1.21.5 {
    /^@Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        List<Component> lines = new java.util.ArrayList<>();
        if (getBlock() instanceof ModBlock block) block.appendHoverText(stack, (net.minecraft.world.level.BlockGetter) null, lines, flag);
        appendHoverText(stack, (Level) null, lines, flag);
        lines.forEach(tooltip);
    }
    ^///?} else {
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendHoverText(stack, (Level) null, tooltip, flag);
    }
    //?}
    *///?}
}
