package com.github.drewchase.fabric.transpo.block;

import com.github.drewchase.fabric.transpo.block.entity.EntityPortalControllerBlockEntity;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.portal.PortalSystem;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The part that holds a portal's settings and its link. Every portal has exactly one. */
public class EntityPortalControllerBlock extends EntityPortalPartBlock implements EntityBlock {
    public EntityPortalControllerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EntityPortalControllerBlockEntity(pos, state);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (level instanceof ServerLevel server) PortalIndex.get(server.getServer()).place(ControllerIndex.key(server, pos));
        super.onPlace(state, level, pos, oldState, moved);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel server)) return;
        NodeIndex.place(server, pos, stack);
        if (!(placer instanceof Player player)) return;
        PortalSystem system = PortalSystem.get(server.getServer());
        Portal portal = PortalIndex.get(server.getServer()).place(ControllerIndex.key(server, pos));
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        if (tag != null) {
            portal.loadSettings(tag.getCompound("Portal"));
            Network network = tag.hasUUID("NetworkId") ? TranspoNetworks.get(server.getServer()).network(tag.getUUID("NetworkId")) : null;
            boolean exit = tag.getBoolean("Exit") && network != null && system.exit(network.getId()) == null;
            if (network != null && network.getType() == TransferType.ENTITY && network.canLink(player)) system.link(portal, network, player, exit ? ControllerMode.OUTPUT : ControllerMode.INPUT);
        }
        if (portal.access() == null || !portal.canUse(player)) portal.setAccess(Access.of(player));
        system.changed(portal);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this) && level.getBlockEntity(pos) instanceof EntityPortalControllerBlockEntity controller) controller.remove();
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        CompoundTag tag = BlockItem.getBlockEntityData(stack);
        String name = tag == null ? "" : NodeIndex.nameOf(tag);
        if (!name.isEmpty()) tooltip.add(Component.translatable("item.transpo.item_network_controller_block.tooltip.name", Component.literal(name).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        if (tag != null && tag.contains("network")) tooltip.add(Component.translatable(tag.getBoolean("Exit") ? "block.transpo.entity_portal_controller.tooltip.exit" : "block.transpo.entity_portal_controller.tooltip.entrance", Component.literal(tag.getString("network")).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.transpo.entity_portal_controller.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
