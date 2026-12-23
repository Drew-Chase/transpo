package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.block.NetworkControllerBlock;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NetworkControllerBlockEntity extends BlockEntity implements NetworkLinked {
    private static final int DISPLAY_INTERVAL = 20;

    private TransferOrder order = TransferOrder.ROUND_ROBIN;
    private @Nullable Network removedLink;
    private ItemStack displayedItem = new ItemStack(Items.ENDER_PEARL);
    private long nextDisplaySync;

    public NetworkControllerBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.NETWORK_CONTROLLER_BLOCK_ENTITY, pos, state);
    }

    public ItemStack getDisplayedItem() {
        return displayedItem;
    }

    public void display(Item item) {
        if (displayedItem.is(item) || !(level instanceof ServerLevel serverLevel)) return;
        displayedItem = new ItemStack(item);
        if (serverLevel.getBlockTicks().hasScheduledTick(worldPosition, getBlockState().getBlock())) return;
        serverLevel.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, nextDisplaySync - serverLevel.getGameTime()));
    }

    public void syncDisplay() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        nextDisplaySync = serverLevel.getGameTime() + DISPLAY_INTERVAL;
        serverLevel.getChunkSource().blockChanged(worldPosition);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        tag.putString("Displayed", BuiltInRegistries.ITEM.getKey(displayedItem.getItem()).toString());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public @Nullable Network getNetwork() {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        ControllerLink link = ControllerIndex.get(serverLevel.getServer()).get(ControllerIndex.key(serverLevel, worldPosition));
        return link == null ? null : TranspoNetworks.get(serverLevel.getServer()).network(link.network());
    }

    @Override
    public void link(Network network, Player player) {
        if (level instanceof ServerLevel serverLevel) NetworkControllerBlock.link(serverLevel, worldPosition, network, player);
    }

    public void unlinkRemoved() {
        removedLink = getNetwork();
        unlink();
    }

    @Override
    public void unlink() {
        if (level instanceof ServerLevel serverLevel) ControllerIndex.get(serverLevel.getServer()).unlink(ControllerIndex.key(serverLevel, worldPosition));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("TransferOrder", order.getId());
        Network network = removedLink != null ? removedLink : getNetwork();
        if (network != null) {
            tag.putUUID("NetworkId", network.getId());
            tag.putString("network", network.getName());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        TransferOrder loaded = TransferOrder.fromId(tag.getString("TransferOrder"));
        order = loaded != null ? loaded : TransferOrder.ROUND_ROBIN;
        ResourceLocation displayed = ResourceLocation.tryParse(tag.getString("Displayed"));
        Item item = displayed == null ? Items.AIR : BuiltInRegistries.ITEM.get(displayed);
        if (item != Items.AIR) displayedItem = new ItemStack(item);
    }

    public void setOrder(TransferOrder order) {
        if (this.order == order) return;
        this.order = order;
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            ControllerIndex.get(serverLevel.getServer()).setOrder(ControllerIndex.key(serverLevel, worldPosition), order);
        }
    }

    public TransferOrder getOrder() {
        return this.order;
    }
}
