package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusFilter;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.bus.Cargo;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.menu.TransferBusMenu;
import com.github.drewchase.fabric.transpo.network.BusPackets.*;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.mojang.authlib.GameProfile;
import io.wispforest.owo.network.OwoNetChannel;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class BusNetworking {
    public static final OwoNetChannel CHANNEL = OwoNetChannel.create(Transpo.id("bus"));
    public static final double REACH_SQUARED = 64;

    private static final int REFRESH_TICKS = 10;
    private static final int MAX_WAITING = 8;

    private BusNetworking() {
    }

    public static void register() {
        CHANNEL.registerClientboundDeferred(BusState.class);
        CHANNEL.registerClientboundDeferred(BusMemberResult.class);
        CHANNEL.registerClientboundDeferred(ConversionPreview.class);
        CHANNEL.registerClientboundDeferred(PumpState.class);

        handle(RequestBusState.class, (packet, viewer) -> {
            viewer.menu.sentState = null;
            viewer.sync();
        });
        handle(SetBusPublic.class, (packet, viewer) -> viewer.system().editAccess(viewer.level, viewer.menu.pos(), viewer.player, access -> access.withPublic(packet.isPublic())));
        handle(RemoveBusMember.class, (packet, viewer) -> viewer.system().editAccess(viewer.level, viewer.menu.pos(), viewer.player, access -> access.withoutMember(packet.player())));
        handle(AddBusMember.class, BusNetworking::addMember);
        handle(RemoveBusFilter.class, BusNetworking::removeFilter);
        CHANNEL.registerServerbound(PreviewConversion.class, (packet, access) -> preview(access.player(), packet.pos()));
        CHANNEL.registerServerbound(ConvertBus.class, (packet, access) -> convert(access.player(), packet.pos(), packet.wholeLine()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % REFRESH_TICKS != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Viewer viewer = Viewer.of(player);
                if (viewer != null) viewer.sync();
            }
        });
    }

    private static <R extends Record> void handle(Class<R> type, BiConsumer<R, Viewer> handler) {
        CHANNEL.registerServerbound(type, (packet, access) -> {
            Viewer viewer = Viewer.of(access.player());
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
            CHANNEL.serverHandle(viewer.player).send(new BusMemberResult(profile == null ? name : profile.getName(), addMember(viewer, profile)));
            viewer.sync();
        });
    }

    private static MemberResult addMember(Viewer viewer, @Nullable GameProfile profile) {
        BlockPos pos = viewer.menu.pos();
        Access access = viewer.system().access(viewer.level, pos);
        if (profile == null || !viewer.system().canEditAccess(viewer.level, pos, viewer.player)) return MemberResult.NOT_FOUND;
        if (access != null && access.owner().equals(profile.getId())) return MemberResult.OWNER;
        if (access != null && access.members().containsKey(profile.getId())) return MemberResult.ALREADY_ADDED;
        if (access != null && access.members().size() >= Network.MAX_MEMBERS) return MemberResult.FULL;
        viewer.system().editAccess(viewer.level, pos, viewer.player, current -> current.withMember(profile.getId(), profile.getName()));
        return MemberResult.ADDED;
    }

    private static void removeFilter(RemoveBusFilter packet, Viewer viewer) {
        BusFilter removed = viewer.system().setFilter(viewer.level, viewer.menu.pos(), null);
        if (removed != null) viewer.player.getInventory().placeItemBackInInventory(removed.mesh());
    }

    private static @Nullable TransferBusBlock held(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (player.isSpectator() || !player.mayBuild() || player.getEyePosition().distanceToSqr(pos.getCenter()) > REACH_SQUARED || !level.isLoaded(pos)) return null;
        if (!(player.getMainHandItem().getItem() instanceof BlockItem item) || !(item.getBlock() instanceof TransferBusBlock block)) return null;
        if (!(level.getBlockState(pos).getBlock() instanceof TransferBusBlock bus) || bus.kind() != block.kind() || bus.tier() == block.tier()) return null;
        return block;
    }

    private static void preview(ServerPlayer player, BlockPos pos) {
        TransferBusBlock block = held(player, pos);
        if (block == null) return;
        BusSystem system = BusSystem.get(player.server);
        boolean allowed = system.canUse(player.serverLevel(), pos, player);
        CHANNEL.serverHandle(player).send(new ConversionPreview(pos, block.tier().ordinal(), allowed ? system.convertible(player.serverLevel(), pos, block.tier()) : 0, allowed));
    }

    private static void convert(ServerPlayer player, BlockPos pos, boolean wholeLine) {
        TransferBusBlock block = held(player, pos);
        if (block == null) return;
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
        if (!creative) {
            player.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), total, player.inventoryMenu.getCraftSlots());
            for (int tier = 0; tier < replaced.length; tier++) refund(player, TransferBusBlock.of(block.kind(), BusTier.byOrdinal(tier)), replaced[tier]);
        }
        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1, 1);
        player.displayClientMessage(Component.translatable(total < needed ? "message.transpo.converted.partial" : "message.transpo.converted", total, block.tier().level(), needed - total), true);
    }

    private static void refund(ServerPlayer player, Block block, int count) {
        while (count > 0) {
            ItemStack stack = new ItemStack(block, Math.min(count, block.asItem().getMaxStackSize()));
            count -= stack.getCount();
            player.getInventory().placeItemBackInInventory(stack);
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
            CHANNEL.serverHandle(player).send(state);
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
            long moving = level.getBlockEntity(pos) instanceof TransferBusBlockEntity bus ? held(bus.kind(), bus, waiting) : 0;
            List<HeldItem> items = new ArrayList<>();
            waiting.object2LongEntrySet().stream().limit(MAX_WAITING).forEach(entry -> items.add(new HeldItem(BuiltInRegistries.ITEM.getId(entry.getKey()), entry.getLongValue())));
            return new BusState(shown, filter != null, filter == null || filter.allow(), filtered, moving, items);
        }

        private static <R> long held(TransferKind<R> kind, TransferBusBlockEntity bus, Object2LongLinkedOpenHashMap<Item> waiting) {
            long moving = 0;
            for (Cargo<R> cargo : bus.held(kind)) {
                if (cargo.moving()) moving += cargo.amount();
                else waiting.addTo(kind.icon(cargo.resource()), cargo.amount());
            }
            return moving;
        }
    }
}
