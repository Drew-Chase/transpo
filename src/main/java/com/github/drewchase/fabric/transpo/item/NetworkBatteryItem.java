package com.github.drewchase.fabric.transpo.item;

import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.block.NetworkPort;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.compat.ModBlockItem;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

/** Sneaking and clicking a controller links the whole stack to its energy network, so the batteries are on it once they are placed. */
public class NetworkBatteryItem extends ModBlockItem {
    public NetworkBatteryItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public @NotNull InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive() || !(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof NetworkPort port)
                || !port.types().contains(NetworkBatteryBlock.TYPE)) return super.useOn(context);
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        return link(level, context.getClickedPos(), context.getItemInHand(), player) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    private static boolean link(ServerLevel level, BlockPos pos, ItemStack stack, Player player) {
        ControllerLink link = ControllerIndex.get(level.getServer()).get(Port.of(level, pos, NetworkBatteryBlock.TYPE));
        Network network = link == null ? null : TranspoNetworks.get(level.getServer()).network(link.network());
        if (network == null) {
            Vanilla.tell(player, Component.translatable("message.transpo.battery.no_network").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!network.canLink(player)) return BusSystem.deny(player);
        CompoundTag tag = StackData.block(stack);
        tag = tag == null ? new CompoundTag() : tag.copy();
        tag.putUUID("NetworkId", network.getId());
        tag.putString("network", network.getName());
        StackData.setBlock(stack, TranspoRegistries.NETWORK_BATTERY_BLOCK_ENTITY, tag);
        level.playSound(null, pos, SoundEvents.SPYGLASS_USE, SoundSource.BLOCKS, 1, 1.4F);
        Vanilla.tell(player, Component.translatable("message.transpo.battery.linked" + (stack.getCount() == 1 ? ".one" : ""), stack.getCount(), Component.literal(network.getName()).withStyle(ChatFormatting.GOLD)));
        return true;
    }
}
