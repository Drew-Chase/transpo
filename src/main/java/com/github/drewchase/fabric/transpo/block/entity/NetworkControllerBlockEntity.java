package com.github.drewchase.fabric.transpo.block.entity;

import com.github.drewchase.fabric.transpo.compat.ModBlockEntity;
import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.Carrier;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A controller's orders and the item it shows. A controller of one type keeps its data at the top of its tag, as it always
 * has; one of several types keeps a tag per type in {@code Channels}.
 */
public class NetworkControllerBlockEntity extends ModBlockEntity implements NetworkLinked, Carrier.Holder, Clearable {
    private static final int DISPLAY_INTERVAL = 20;

    private final Map<TransferType, TransferOrder> orders = new EnumMap<>(TransferType.class);
    /** What pipes of other mods bring to this controller or take from it. */
    private final Map<TransferType, Carrier> carriers = new EnumMap<>(TransferType.class);
    private @Nullable Map<TransferType, Network> removedLinks;
    private @Nullable CompoundTag removedName;
    private ItemStack displayedItem = new ItemStack(Items.ENDER_PEARL);
    private long nextDisplaySync;

    public NetworkControllerBlockEntity(BlockPos pos, BlockState state) {
        super(TranspoRegistries.NETWORK_CONTROLLER_BLOCK_ENTITY, pos, state);
        for (TransferType type : ((ControllerBlock) state.getBlock()).types()) carriers.put(type, new Carrier(this, TransferKind.of(type)));
    }

    @Override
    public @Nullable Carrier carrier(TransferType type) {
        return carriers.get(type);
    }

    public Collection<Carrier> carriers() {
        return carriers.values();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        carriers.values().forEach(Carrier::attach);
    }

    @Override
    public void clearContent() {
        carriers.values().forEach(carrier -> BusSystem.clear(level, carrier));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        carriers.values().forEach(Carrier::detach);
    }

    private List<TransferType> types() {
        return ((ControllerBlock) getBlockState().getBlock()).types();
    }

    /** The part of a controller's tag that belongs to one type. */
    public static CompoundTag channel(CompoundTag tag, List<TransferType> types, TransferType type) {
        return types.size() == 1 ? tag : tag.getCompound("Channels").getCompound(type.id());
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
    public @Nullable Network getNetwork(TransferType type) {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        ControllerLink link = ControllerIndex.get(serverLevel.getServer()).get(Port.of(serverLevel, worldPosition, type));
        return link == null ? null : TranspoNetworks.get(serverLevel.getServer()).network(link.network());
    }

    @Override
    public void link(Network network, Player player) {
        if (level instanceof ServerLevel serverLevel) ControllerBlock.link(serverLevel, worldPosition, network, player);
    }

    public void unlinkRemoved() {
        removedLinks = new EnumMap<>(TransferType.class);
        for (TransferType type : types()) {
            Network network = getNetwork(type);
            if (network != null) removedLinks.put(type, network);
            unlink(type);
        }
        if (!(level instanceof ServerLevel serverLevel)) return;
        removedName = new CompoundTag();
        NodeIndex.write(serverLevel, worldPosition, removedName);
        NodeIndex.remove(serverLevel, worldPosition);
    }

    @Override
    public void unlink(TransferType type) {
        if (level instanceof ServerLevel serverLevel) ControllerIndex.get(serverLevel.getServer()).unlink(Port.of(serverLevel, worldPosition, type));
    }

    @Override
    public @Nullable ControllerMode getMode(TransferType type) {
        return ((ControllerBlock) getBlockState().getBlock()).mode(getBlockState(), type);
    }

    @Override
    public void setMode(TransferType type, ControllerMode mode) {
        if (level != null) level.setBlockAndUpdate(worldPosition, ((ControllerBlock) getBlockState().getBlock()).withMode(getBlockState(), type, mode));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (removedName != null) tag.merge(removedName);
        else if (level != null) NodeIndex.write(level, worldPosition, tag);
        CompoundTag pipes = new CompoundTag();
        carriers.forEach((type, carrier) -> {
            if (carrier.isBlank()) return;
            CompoundTag held = new CompoundTag();
            carrier.save(held);
            pipes.put(type.id(), held);
        });
        if (!pipes.isEmpty()) tag.put("Pipes", pipes);
        List<TransferType> types = types();
        if (types.size() == 1) {
            save(types.get(0), tag);
            return;
        }
        CompoundTag channels = new CompoundTag();
        for (TransferType type : types) {
            CompoundTag channel = new CompoundTag();
            save(type, channel);
            channels.put(type.id(), channel);
        }
        tag.put("Channels", channels);
    }

    private void save(TransferType type, CompoundTag tag) {
        tag.putString("TransferOrder", getOrder(type).getId());
        Network network = removedLinks != null ? removedLinks.get(type) : getNetwork(type);
        if (network == null) return;
        tag.putUUID("NetworkId", network.getId());
        tag.putString("network", network.getName());
    }

    /** What pipes of other mods left here falls to the ground, so the item must not have it as well. */
    @Override
    protected void saveForItem(CompoundTag tag) {
        super.saveForItem(tag);
        tag.remove("Pipes");
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        for (TransferType type : types()) {
            TransferOrder order = TransferOrder.fromId(channel(tag, types(), type).getString("TransferOrder"));
            orders.put(type, order != null ? order : TransferOrder.ROUND_ROBIN);
        }
        carriers.forEach((type, carrier) -> carrier.load(tag.getCompound("Pipes").getCompound(type.id())));
        ResourceLocation displayed = ResourceLocation.tryParse(tag.getString("Displayed"));
        Item item = displayed == null ? Items.AIR : BuiltInRegistries.ITEM.get(displayed);
        if (item != Items.AIR) displayedItem = new ItemStack(item);
    }

    @Override
    public void setOrder(TransferType type, TransferOrder order) {
        if (getOrder(type) == order) return;
        orders.put(type, order);
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            ControllerIndex.get(serverLevel.getServer()).setOrder(Port.of(serverLevel, worldPosition, type), order);
        }
    }

    @Override
    public TransferOrder getOrder(TransferType type) {
        return orders.getOrDefault(type, TransferOrder.ROUND_ROBIN);
    }
}
