package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.config.Settings;
import net.minecraft.world.phys.Vec3;
import com.github.drewchase.fabric.transpo.block.ConvertibleBlock;
import com.github.drewchase.fabric.transpo.block.ConvertibleStorage;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusFilter;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.Carrier;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.network.BusPackets.*;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.Network;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class BusNetworking {
    public static final double REACH_SQUARED = 64;

    private static final int REFRESH_TICKS = 10;
    private static final int MAX_WAITING = 8;

    private BusNetworking() {
    }

    public static void register() {
        Packets.toClient(BusState.class);
        Packets.toClient(BusMemberResult.class);
        Packets.toClient(ConversionPreview.class);
        Packets.toClient(PumpState.class);

        handle(RequestBusState.class, (packet, viewer) -> {
            viewer.menu.sentState = null;
            viewer.sync();
        });
        handle(SetBusPublic.class, (packet, viewer) -> viewer.system().editAccess(viewer.level, viewer.menu.pos(), viewer.player, access -> access.withPublic(packet.isPublic())));
        handle(RemoveBusMember.class, (packet, viewer) -> viewer.system().editAccess(viewer.level, viewer.menu.pos(), viewer.player, access -> access.withoutMember(packet.player())));
        handle(AddBusMember.class, BusNetworking::addMember);
        handle(RemoveBusFilter.class, BusNetworking::removeFilter);
        Packets.toServer(PreviewConversion.class, (packet, player) -> preview(player, packet.pos()));
        Packets.toServer(ConvertBus.class, (packet, player) -> convert(player, packet.pos(), packet.wholeLine()));

        Events.serverTick(server -> {
            if (server.getTickCount() % REFRESH_TICKS != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Viewer viewer = Viewer.of(player);
                if (viewer != null) viewer.sync();
            }
        });
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<R, Viewer> handler) {
        Packets.toServer(type, (packet, player) -> {
            Viewer viewer = Viewer.of(player);
            if (viewer == null || !viewer.system().canUse(viewer.level, viewer.menu.pos(), viewer.player)) return;
            handler.accept(packet, viewer);
            viewer.sync();
        });
    }

    private static void addMember(AddBusMember packet, Viewer viewer) {
        String name = packet.name().trim();
        PlayerLookup.find(viewer.player.server, name, profile -> {
            Viewer current = Viewer.of(viewer.player);
            if (current == null || current.menu != viewer.menu) return;
            Packets.send(viewer.player, new BusMemberResult(profile == null ? name : profile.name(), addMember(viewer, profile)));
            viewer.sync();
        });
    }

    private static MemberResult addMember(Viewer viewer, @Nullable PlayerLookup.Found profile) {
        BlockPos pos = viewer.menu.pos();
        Access access = viewer.system().access(viewer.level, pos);
        if (profile == null || !viewer.system().canEditAccess(viewer.level, pos, viewer.player)) return MemberResult.NOT_FOUND;
        if (access != null && access.owner().equals(profile.id())) return MemberResult.OWNER;
        if (access != null && access.members().containsKey(profile.id())) return MemberResult.ALREADY_ADDED;
        if (access != null && access.members().size() >= Settings.NETWORK_PLAYERS.get()) return MemberResult.FULL;
        viewer.system().editAccess(viewer.level, pos, viewer.player, current -> current.withMember(profile.id(), profile.name()));
        return MemberResult.ADDED;
    }

    private static void removeFilter(RemoveBusFilter packet, Viewer viewer) {
        BusFilter removed = viewer.system().setFilter(viewer.level, viewer.menu.pos(), null);
        if (removed != null) Vanilla.give(viewer.player, removed.mesh());
    }

    private static @Nullable ConvertibleBlock held(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (player.isSpectator() || !player.mayBuild() || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > REACH_SQUARED || !level.isLoaded(pos)) return null;
        if (!(player.getMainHandItem().getItem() instanceof BlockItem item) || !(item.getBlock() instanceof ConvertibleBlock block)) return null;
        return level.getBlockState(pos).getBlock() instanceof ConvertibleBlock old && old.convertsTo(item.getBlock()) ? block : null;
    }

    private static void preview(ServerPlayer player, BlockPos pos) {
        ConvertibleBlock block = held(player, pos);
        if (block == null) return;
        ServerLevel level = player.serverLevel();
        BusSystem system = BusSystem.get(player.server);
        boolean allowed;
        int line = 0;
        if (level.getBlockState(pos).getBlock() instanceof ConvertibleStorage storage) {
            allowed = storage.canConvert(level, pos, player);
            if (allowed) line = storage.joined(level, pos).size();
        } else {
            allowed = system.canUse(level, pos, player);
            if (allowed) line = system.convertible(level, pos, block.tier());
        }
        Packets.send(player, new ConversionPreview(pos, block.tier().ordinal(), line, allowed));
    }

    private static void convert(ServerPlayer player, BlockPos pos, boolean wholeLine) {
        ConvertibleBlock held = held(player, pos);
        if (held instanceof ConvertibleStorage storage) convertStorage(player, pos, storage, wholeLine);
        if (!(held instanceof TransferBusBlock block)) return;
        ServerLevel level = player.serverLevel();
        BusSystem system = BusSystem.get(player.server);
        system.verify(level, pos);
        if (!system.canUse(level, pos, player)) {
            BusSystem.deny(player);
            return;
        }
        boolean creative = player.getAbilities().instabuild;
        Item item = block.asItem();
        int needed = wholeLine ? system.convertible(level, pos, block.tier()) : 1;
        int[] replaced = system.convert(level, pos, block, wholeLine, creative ? Integer.MAX_VALUE : player.getInventory().countItem(item), player);
        int total = 0;
        for (int count : replaced) total += count;
        if (total == 0) return;
        Vanilla.swung(player, InteractionHand.MAIN_HAND);
        if (!creative) {
            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), /*? if >=26.3 {*//*false, *//*?}*/total, player.inventoryMenu.getCraftSlots());
            for (int tier = 0; tier < replaced.length; tier++) refund(player, TransferBusBlock.of(block.kind(), BusTier.byOrdinal(tier)), replaced[tier]);
        }
        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1, 1);
        Vanilla.tell(player, Component.translatable(total < needed ? "message.transpo.converted.partial" : "message.transpo.converted", total, block.tier().level(), needed - total));
    }

    /** Tanks and batteries, which all have the same tier if they are joined. */
    private static void convertStorage(ServerPlayer player, BlockPos pos, ConvertibleStorage target, boolean all) {
        ServerLevel level = player.serverLevel();
        ConvertibleStorage old = (ConvertibleStorage) level.getBlockState(pos).getBlock();
        if (!old.canConvert(level, pos, player)) {
            BusSystem.deny(player);
            return;
        }
        boolean creative = player.getAbilities().instabuild;
        Item item = target.block().asItem();
        int available = creative ? Integer.MAX_VALUE : ConvertibleBlock.available(player.getInventory(), item);
        String key = "message.transpo.converted." + target.family();
        if (available == 0) {
            Vanilla.tell(player, Component.translatable(key + ".filled").withStyle(ChatFormatting.RED));
            return;
        }
        int needed = all ? old.joined(level, pos).size() : 1;
        int total = old.convert(level, pos, target, all, available, player);
        if (total < 0) Vanilla.tell(player, Component.translatable("message.transpo.converted.full", target.tier().level()).withStyle(ChatFormatting.RED));
        if (total <= 0) return;
        Vanilla.swung(player, InteractionHand.MAIN_HAND);
        if (!creative) {
            player.getInventory().clearOrCountMatchingItems(stack -> ConvertibleBlock.isEmpty(stack, item), /*? if >=26.3 {*//*false, *//*?}*/total, player.inventoryMenu.getCraftSlots());
            refund(player, old.block(), total);
        }
        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1, 1);
        Vanilla.tell(player, Component.translatable(total < needed ? key + ".partial" : key, total, target.tier().level(), needed - total));
    }

    private static void refund(ServerPlayer player, Block block, int count) {
        while (count > 0) {
            ItemStack stack = new ItemStack(block, Math.min(count, new ItemStack(block.asItem()).getMaxStackSize()));
            count -= stack.getCount();
            Vanilla.give(player, stack);
        }
    }

    private record Viewer(ServerPlayer player, TransferBusMenu menu, ServerLevel level) {
        static @Nullable Viewer of(ServerPlayer player) {
            if (player.hasDisconnected() || !(player.containerMenu instanceof TransferBusMenu menu) || menu.level() == null || !menu.stillValid(player)) return null;
            return new Viewer(player, menu, menu.level());
        }

        BusSystem system() {
            return BusSystem.get(player.server);
        }

        void sync() {
            if (!system().canUse(level, menu.pos(), player)) {
                player.closeContainer();
                BusSystem.deny(player);
                return;
            }
            BusState state = state();
            if (state.equals(menu.sentState)) return;
            menu.sentState = state;
            Packets.send(player, state);
        }

        private BusState state() {
            BlockPos pos = menu.pos();
            Network network = system().attachedNetwork(level, pos, null);
            Access access = system().access(level, pos);
            List<NetworkMember> members = new ArrayList<>();
            if (network == null && access != null && access.canEdit(player)) access.members().forEach((id, name) -> members.add(new NetworkMember(id, name)));
            BusAccess shown = new BusAccess(
                    network == null ? "" : network.getName(),
                    network != null ? network.getOwnerName() : access == null ? "" : access.ownerName(),
                    network != null ? network.isPublic() : access == null || access.isPublic(),
                    system().canEditAccess(level, pos, player),
                    members);
            BusFilter filter = system().filter(level, pos);
            List<Integer> filtered = filter == null ? List.of() : filter.items().stream().map(BuiltInRegistries.ITEM::getId).sorted().toList();
            Object2LongLinkedOpenHashMap<Item> waiting = new Object2LongLinkedOpenHashMap<>();
            long moving = level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus ? held(bus.carrier().kind(), bus.carrier(), waiting) : 0;
            List<HeldItem> items = new ArrayList<>();
            waiting.object2LongEntrySet().stream().limit(MAX_WAITING).forEach(entry -> items.add(new HeldItem(BuiltInRegistries.ITEM.getId(entry.getKey()), entry.getLongValue())));
            return new BusState(shown, filter != null, filter == null || filter.allow(), filtered, moving, items);
        }

        private static <R> long held(TransferKind<R> kind, Carrier bus, Object2LongLinkedOpenHashMap<Item> waiting) {
            long moving = 0;
            for (Cargo<R> cargo : bus.held(kind)) {
                if (cargo.moving()) moving += cargo.amount();
                else waiting.addTo(kind.icon(cargo.resource()), cargo.amount());
            }
            return moving;
        }
    }
}
