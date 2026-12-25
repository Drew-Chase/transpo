package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.compat.ModItem;
import com.github.drewchase.fabric.transpo.menu.NetworkMenuFactory;
import com.github.drewchase.fabric.transpo.platform.Menus;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
//? if >=1.21.2 {
/*import net.minecraft.world.InteractionResult;
*///?} else
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Shows, edits and deletes networks from anywhere. It links nothing, because it is no block. */
public class WirelessControllerItem extends ModItem {
    private final List<TransferType> types;

    public WirelessControllerItem(Properties properties, List<TransferType> types) {
        super(properties.stacksTo(1));
        this.types = types;
    }

    /** Spelled out, because Fabric gives every item a Settings of its own in newer versions. */
    private static boolean turnedOn() {
        return com.github.drewchase.fabric.transpo.config.Settings.WIRELESS_CONTROLLERS.on();
    }

    @Override
    public @NotNull /*? if >=1.21.2 {*//*InteractionResult*//*?} else {*/InteractionResultHolder<ItemStack>/*?}*/ use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!turnedOn()) {
            if (!level.isClientSide()) Vanilla.tell(player, Component.translatable("message.transpo.wireless_off").withStyle(ChatFormatting.RED));
        } else if (!level.isClientSide()) Menus.open(player, new NetworkMenuFactory(null, types, 0, stack.getHoverName(), user -> user.isAlive() && turnedOn() && user.getItemInHand(hand).is(this)));
        return Vanilla.used(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("item.transpo.wireless_controller.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
