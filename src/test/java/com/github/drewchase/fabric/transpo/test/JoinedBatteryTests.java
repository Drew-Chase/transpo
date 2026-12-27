package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.block.ControllerBlock;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.block.NetworkBatteryBlock;
import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.block.entity.NetworkBatteryBlockEntity;
import com.github.drewchase.fabric.transpo.block.entity.NetworkLinked;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.menu.NetworkControllerMenu;
import com.github.drewchase.fabric.transpo.network.BusNetworking;
import com.github.drewchase.fabric.transpo.network.NodeNetworking;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.storage.FluidStorage;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

/** Batteries that touch are one large battery, and tanks and batteries change their tier in place. */
public class JoinedBatteryTests extends TestRig {
    private static final long BUCKET = FluidStorage.BUCKET;

    static void build() {
        linking();
        placing();
        access();
        carried();
        clicked();
        otherTiers();
        held();
        apart();
        unlinked();
        breaking();
        looks();
        unloaded();
        nodes();
        oldWorld();
        upgradeOne();
        upgradeAll();
        downgrade();
        filledItems();
        tanks();
        tankDowngrade();
        many();
    }

    private static BatteryIndex index() {
        return BatteryIndex.get(server);
    }

    private static BatteryIndex.Group group(BlockPos pos) {
        return index().group(BatteryTests.k(pos));
    }

    private static UUID network(BlockPos pos) {
        return index().network(BatteryTests.k(pos));
    }

    private static NetworkLinked block(BlockPos pos) {
        return (NetworkLinked) w.getBlockEntity(pos);
    }

    private static Block battery(int tier) {
        return TranspoRegistries.NETWORK_BATTERIES.get(tier - 1);
    }

    private static Block tank(int tier) {
        return TranspoRegistries.TANKS.get(tier - 1);
    }

    private static Network closed(Player owner) {
        Network network = Network.create(owner, TransferType.ENERGY, "closed " + slot, Items.REDSTONE, DyeColor.RED, false);
        TranspoNetworks.get(server).add(network);
        return network;
    }

    private static ServerPlayer someone(String name) {
        return TestPlatform.player(w, new GameProfile(UUID.randomUUID(), name));
    }

    /** Places an item as a player who clicked one side of a block. */
    private static BlockPos place(Player who, ItemStack stack, BlockPos against, Direction side) {
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(w, who, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(against), side, against, false)) {
        });
        return against.relative(side);
    }

    private static ItemStack holding(int tier, long energy, Network network, String name) {
        CompoundTag tag = new CompoundTag();
        if (energy > 0) tag.putLong("Energy", energy);
        if (network != null) tag.putUUID("NetworkId", network.getId());
        if (!name.isEmpty()) tag.putString("NodeName", name);
        return Game.holding(battery(tier), tag);
    }

    private static boolean shows(BlockPos pos, Direction... sides) {
        var state = w.getBlockState(pos);
        for (Direction side : Direction.values()) if (state.getValue(NetworkBatteryBlock.side(side)) != List.of(sides).contains(side)) return false;
        return true;
    }

    private static int charge(BlockPos pos) {
        return w.getBlockState(pos).getValue(NetworkBatteryBlock.CHARGE);
    }

    private static void linking() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY), m = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 100_000, null);
        BatteryTests.bat(p.east(), 1, 20_001, null);
        BatteryTests.bat(p.east(2), 1, 0, null);
        eq("joined: three are one", 3, group(p).size());
        eq("joined: energy adds up", 120_001, group(p.east(2)).energy());
        eq("joined: capacity adds up", 3 * BatteryIndex.capacity(BusTier.TIER_1), group(p).capacity());
        block(p.east(2)).link(n, player);
        check("joined: linking one links all", n.getId().equals(network(p)) && n.getId().equals(network(p.east())) && n.getId().equals(network(p.east(2))), "");
        eq("joined: linking keeps the energy", 120_001, BatteryTests.pool(n));
        check("joined: it shows at once", shows(p, Direction.EAST) && shows(p.east(), Direction.EAST, Direction.WEST) && shows(p.east(2), Direction.WEST), w.getBlockState(p.east()));
        block(p).link(m, player);
        check("joined: another network takes all of it", BatteryTests.pool(m) == 120_001 && index().pool(n.getId()) == null, BatteryTests.pool(m));
        block(p.east()).unlink(TransferType.ENERGY);
        check("joined: unlinking one unlinks all", network(p) == null && network(p.east(2)) == null && index().pool(m.getId()) == null, "");
        eq("joined: unlinking keeps the energy", 120_001, group(p).energy());
    }

    private static void placing() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY), m = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 5_000, n);
        BatteryTests.bat(p.east(2), 1, 7_000, m);
        BlockPos between = place(player, new ItemStack(battery(1)), p.east(2), Direction.WEST);
        check("placed: joins the one it was placed against", between.equals(p.east()) && m.getId().equals(network(between)), network(between));
        check("placed: and only that one", group(p).size() == 1 && group(between).size() == 2 && shows(between, Direction.EAST) && shows(p), w.getBlockState(between));
        check("placed: energy stays", BatteryTests.pool(n) == 5_000 && BatteryTests.pool(m) == 7_000, "");
        w.setBlockAndUpdate(p.north().below(), Blocks.STONE.defaultBlockState());
        BlockPos beside = place(player, new ItemStack(battery(1)), p.north().below(), Direction.UP);
        check("placed: on the ground beside one it joins as well", n.getId().equals(network(beside)) && group(p).size() == 2, network(beside));
        // Linking the rest to the same network makes it one.
        block(between).link(n, player);
        eq("placed: the same network makes it one", 4, group(p).size());
        eq("placed: with the energy of both", 12_000, BatteryTests.pool(n));
    }

    private static void access() {
        BlockPos p = next();
        ServerPlayer owner = someone("owner"), stranger = someone("stranger");
        Network n = closed(owner);
        BatteryTests.bat(p, 1, 5_000, null);
        block(p).link(n, owner);
        BlockPos theirs = place(stranger, new ItemStack(battery(1)), p, Direction.EAST);
        check("access: a stranger does not join a private network", network(theirs) == null && group(p).size() == 1 && shows(p), network(theirs));
        ServerPlayer friend = someone("friend");
        TranspoNetworks.get(server).addMember(server, n, friend.getUUID(), "friend");
        BlockPos added = place(friend, new ItemStack(battery(1)), p, Direction.WEST);
        check("access: a member joins", n.getId().equals(network(added)) && group(p).size() == 2, network(added));
        TranspoNetworks.get(server).removeMember(server, n, friend.getUUID());
        check("access: without access it leaves", network(added) == null && n.getId().equals(network(p)) && group(p).size() == 1, network(added));
        eq("access: energy adds up", 5_000, BatteryTests.pool(n) + group(added).energy());
    }

    private static void carried() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY), m = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 1_000, null);
        NodeIndex.get(server).rename(BatteryTests.k(p), "Cellar");
        BlockPos second = place(player, holding(1, 500, n, "Attic"), p, Direction.EAST);
        check("carried: its network links the others", n.getId().equals(network(p)) && n.getId().equals(network(second)), network(p));
        eq("carried: its energy comes along", 1_500, BatteryTests.pool(n));
        check("carried: the name that was there stays", NodeIndex.get(server).name(BatteryTests.k(second)).equals("Cellar"), NodeIndex.get(server).name(BatteryTests.k(second)));
        BlockPos third = place(player, holding(1, 70, m, ""), second, Direction.EAST);
        check("carried: placed on others, it takes over their network", n.getId().equals(network(third)) && group(second).size() == 3, network(third));
        eq("carried: and brings its energy", 1_570, BatteryTests.pool(n));
        // On the ground beside them, it keeps the network somebody chose for it.
        w.setBlockAndUpdate(p.north().below(), Blocks.STONE.defaultBlockState());
        BlockPos beside = place(player, holding(1, 30, m, ""), p.north().below(), Direction.UP);
        check("carried: beside others it keeps its own network", m.getId().equals(network(beside)) && group(p).size() == 3 && BatteryTests.pool(m) == 30, network(beside));
        // A private network must not take what a stranger places.
        Network secret = closed(someone("keeper"));
        BlockPos q = next();
        BatteryTests.bat(q, 1, 10, null);
        block(q).link(secret, someone("keeper"));
        BlockPos own = place(someone("guest"), holding(1, 40, m, ""), q, Direction.EAST);
        check("carried: on a private one it keeps its own", m.getId().equals(network(own)) && group(q).size() == 1, network(own));
    }

    /** The way a player does it: sneaking, because the battery would open its screen otherwise. */
    private static void clicked() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 1_000, n);
        w.setBlockAndUpdate(p.east().below(), Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(p.south(3), Blocks.STONE.defaultBlockState());
        w.setBlockAndUpdate(p.south(5), TranspoRegistries.VOID_GENERATOR.defaultBlockState());
        at(70, () -> {
            ServerPlayer who = PortalTests.real("builder", w, Vec3.atCenterOf(p.north(2)));
            who.setGameMode(GameType.SURVIVAL);
            sneakClick(who, new ItemStack(battery(1), 2), p, Direction.UP);
            check("clicked: on a battery it is on the same network", n.getId().equals(network(p.above())) && group(p).size() == 2, network(p.above()));
            eq("clicked: one was used", 1, who.getMainHandItem().getCount());
            sneakClick(who, new ItemStack(battery(1)), p.east().below(), Direction.UP);
            check("clicked: on the ground beside it as well", n.getId().equals(network(p.east())) && group(p).size() == 3, network(p.east()));
            sneakClick(who, holding(1, 500, null, "Spare"), p.south(3), Direction.UP);
            BlockPos filled = p.south(3).above();
            eq("clicked: a filled battery keeps its energy", 500, index().energy(BatteryTests.k(filled)));
            check("clicked: and its name", NodeIndex.get(server).name(BatteryTests.k(filled)).equals("Spare"), NodeIndex.get(server).name(BatteryTests.k(filled)));
            sneakClick(who, new ItemStack(TranspoRegistries.ENERGY_CABLES.get(0)), p.south(3), Direction.SOUTH);
            BlockPos cable = p.south(4);
            check("clicked: a cable belongs to its player", BusSystem.get(server).access(w, cable) != null && BusSystem.get(server).access(w, cable).owner().equals(who.getUUID()), BusSystem.get(server).access(w, cable));
            check("clicked: it pulls from a generator by itself", BusSystem.get(server).mode(w, cable, Direction.SOUTH) == FaceMode.PULL, BusSystem.get(server).mode(w, cable, Direction.SOUTH));
        });
        at(95, () -> check("clicked: they look like one", shows(p, Direction.UP, Direction.EAST), w.getBlockState(p)));
    }

    private static void sneakClick(ServerPlayer who, ItemStack stack, BlockPos pos, Direction side) {
        who.setShiftKeyDown(true);
        who.setItemInHand(InteractionHand.MAIN_HAND, stack);
        who.gameMode.useItemOn(who, w, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(side.getStepX() * .5, side.getStepY() * .5, side.getStepZ() * .5), side, pos, false));
        who.setShiftKeyDown(false);
    }

    /** Other tiers do not join, but they are on the same network. */
    private static void otherTiers() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY), m = net(TransferType.ENERGY);
        BatteryTests.bat(p, 4, 1_000, n);
        BlockPos on = place(player, new ItemStack(battery(1)), p, Direction.UP);
        check("other tier: placed on a battery, it is on its network", n.getId().equals(network(on)), network(on));
        w.setBlockAndUpdate(p.east().below(), Blocks.STONE.defaultBlockState());
        BlockPos beside = place(player, new ItemStack(battery(2)), p.east().below(), Direction.UP);
        check("other tier: on the ground beside it as well", n.getId().equals(network(beside)), network(beside));
        check("other tier: but they do not join", group(p).size() == 1 && group(on).size() == 1 && group(beside).size() == 1 && shows(p) && shows(on) && shows(beside), w.getBlockState(on));
        // One of the same tier counts more.
        BlockPos q = next();
        BatteryTests.bat(q.west(), 2, 0, m);
        BatteryTests.bat(q.east(), 1, 0, n);
        w.setBlockAndUpdate(q.below(), Blocks.STONE.defaultBlockState());
        BlockPos middle = place(player, new ItemStack(battery(1)), q.below(), Direction.UP);
        check("other tier: the same tier goes first", n.getId().equals(network(middle)) && group(middle).size() == 2, network(middle));
        // Batteries nobody linked stay that way.
        BlockPos r = next();
        BatteryTests.bat(r, 4, 0, null);
        BlockPos linked = place(player, holding(1, 0, n, ""), r, Direction.UP);
        check("other tier: a linked one links no other tier", network(r) == null && n.getId().equals(network(linked)), network(r));
    }

    /** Sneaking and clicking a controller links the batteries in the hand. */
    private static void held() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY), items = net(TransferType.ITEM);
        controller(w, p, TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, n);
        controller(w, p.east(4), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, null);
        controller(w, p.south(4), TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, items);
        w.setBlockAndUpdate(p.west(4), TranspoRegistries.UNIVERSAL_CONTROLLER.defaultBlockState());
        ControllerBlock.link(w, p.west(4), n, player);
        ServerPlayer keeper = someone("keeper");
        Network secret = closed(keeper);
        w.setBlockAndUpdate(p.north(4), TranspoRegistries.ENERGY_NETWORK_CONTROLLER_BLOCK.defaultBlockState());
        ControllerBlock.link(w, p.north(4), secret, keeper);
        at(75, () -> {
            ServerPlayer who = PortalTests.real("linker", w, Vec3.atCenterOf(p.above(2)));
            who.setGameMode(GameType.SURVIVAL);
            sneakClick(who, new ItemStack(battery(1), 5), p, Direction.UP);
            ItemStack stack = who.getMainHandItem();
            check("held: the whole stack is linked", stack.getCount() == 5 && n.getId().equals(linked(stack)) && Game.block(stack).getString("network").equals(n.getName()), Game.block(stack));
            check("held: nothing is placed", w.getBlockState(p.above()).isAir(), w.getBlockState(p.above()));
            BlockPos far = p.above(8);
            w.setBlockAndUpdate(far.below(), Blocks.STONE.defaultBlockState());
            place(who, stack, far.below(), Direction.UP);
            check("held: once placed it is on the network", n.getId().equals(network(far)), network(far));
            ItemStack drop = Block.getDrops(w.getBlockState(far), w, far, w.getBlockEntity(far), who, ItemStack.EMPTY).get(0);
            check("held: it stacks with one that was picked up", stack.getCount() == 4 && Game.block(stack).equals(Game.block(drop)), Game.block(stack) + " " + Game.block(drop));
            sneakClick(who, holding(1, 700, null, "Spare"), p, Direction.UP);
            check("held: it keeps its energy and name", Game.block(who.getMainHandItem()).getLong("Energy") == 700 && NodeIndex.nameOf(Game.block(who.getMainHandItem())).equals("Spare") && n.getId().equals(linked(who.getMainHandItem())), Game.block(who.getMainHandItem()));
            sneakClick(who, new ItemStack(battery(3)), p.west(4), Direction.UP);
            check("held: a universal controller links as well", n.getId().equals(linked(who.getMainHandItem())), Game.block(who.getMainHandItem()));
            sneakClick(who, new ItemStack(battery(1)), p.east(4), Direction.UP);
            check("held: a controller without a network links nothing", linked(who.getMainHandItem()) == null && who.getMainHandItem().getCount() == 1 && w.getBlockState(p.east(4).above()).isAir(), "");
            sneakClick(who, new ItemStack(battery(1)), p.north(4), Direction.UP);
            check("held: no link to a private network", linked(who.getMainHandItem()) == null && who.getMainHandItem().getCount() == 1, "");
            sneakClick(who, new ItemStack(battery(1)), p.south(4), Direction.UP);
            check("held: on an item controller it is placed as before", w.getBlockState(p.south(4).above()).is(battery(1)), w.getBlockState(p.south(4).above()));
        });
    }

    private static UUID linked(ItemStack stack) {
        CompoundTag tag = Game.block(stack);
        return tag.hasUUID("NetworkId") ? tag.getUUID("NetworkId") : null;
    }

    private static void apart() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 1_000, n);
        BatteryTests.bat(p.east(), 2, 2_000, n);
        check("apart: tiers do not join", group(p).size() == 1 && group(p.east()).size() == 1, "");
        at(25, () -> check("apart: and do not look so", shows(p) && shows(p.east()), w.getBlockState(p)));
    }

    private static void unlinked() {
        BlockPos p = next();
        for (int i = 0; i < 3; i++) BatteryTests.bat(p.above(i), 1, i == 0 ? 100 : 0, null);
        eq("unlinked: all have a share", 34, index().energy(BatteryTests.k(p)));
        eq("unlinked: also the last", 33, index().energy(BatteryTests.k(p.above(2))));
        w.removeBlock(p.above(), false);
        eq("unlinked: a gap makes two", 1, group(p).size());
        eq("unlinked: each keeps its share", 67, group(p).energy() + group(p.above(2)).energy());
    }

    private static void breaking() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        for (int i = 0; i < 5; i++) BatteryTests.bat(p.east(i), 1, 100_000, null);
        block(p).link(n, player);
        NodeIndex.get(server).rename(group(p), "Hall");
        var state = w.getBlockState(p.east(2));
        var entity = w.getBlockEntity(p.east(2));
        w.removeBlock(p.east(2), false);
        ItemStack drop = Game.drops(state, w, p.east(2), entity).get(0);
        eq("broken: takes its share", 100_000, Game.block(drop).getLong("Energy"));
        eq("broken: the rest stays", 400_000, BatteryTests.pool(n));
        check("broken: both parts keep network and name", group(p).size() == 2 && group(p.east(3)).size() == 2 && n.getId().equals(network(p.east(4))) && NodeIndex.get(server).name(group(p)).equals("Hall") && NodeIndex.get(server).name(group(p.east(3))).equals("Hall"), "");
        check("broken: the gap closes at once", shows(p.east(), Direction.WEST) && shows(p.east(3), Direction.EAST), w.getBlockState(p.east()));
        place(player, drop, p.east(), Direction.EAST);
        check("broken: put back, all are one", group(p).size() == 5 && BatteryTests.pool(n) == 500_000, group(p).size());
        w.setBlockAndUpdate(p.east(4), Blocks.STONE.defaultBlockState());
        check("broken: also replaced by another block", group(p).size() == 4 && shows(p.east(3), Direction.WEST), w.getBlockState(p.east(3)));
        ToolTests.wrench(player, p.east(3), Direction.UP, true);
        eq("broken: the wrench takes only one", 3, group(p).size());
        player.getInventory().clearContent();
    }

    private static void looks() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        long one = BatteryIndex.capacity(BusTier.TIER_1);
        for (int x = 0; x < 2; x++) for (int y = 0; y < 3; y++) BatteryTests.bat(p.offset(x, y, 0), 1, 0, n);
        index().pool(n.getId()).set(3 * one);
        ((NetworkBatteryBlockEntity) w.getBlockEntity(p)).refreshAll();
        check("looks: fills from the bottom", charge(p) == 8 && charge(p.east().above()) == 4 && charge(p.above(2)) == 0, charge(p) + " " + charge(p.above()) + " " + charge(p.above(2)));
        index().pool(n.getId()).set(1);
        ((NetworkBatteryBlockEntity) w.getBlockEntity(p)).refreshAll();
        check("looks: a bit of energy shows", charge(p) == 1 && charge(p.above()) == 0, charge(p));
        index().pool(n.getId()).set(6 * one);
        ((NetworkBatteryBlockEntity) w.getBlockEntity(p)).refreshAll();
        check("looks: full", charge(p.above(2)) == 8, charge(p.above(2)));
        // As after the capacity was lowered.
        index().pool(n.getId()).set(9 * one);
        ((NetworkBatteryBlockEntity) w.getBlockEntity(p)).refreshAll();
        check("looks: more than full", charge(p.above(2)) == 8, charge(p.above(2)));
    }

    /** The index knows batteries whose chunks are not loaded. */
    private static void unloaded() {
        Network n = net(TransferType.ENERGY);
        BlockPos far = new BlockPos(7008, -55, 7000);
        for (int i = 0; i < 32; i++) index().place(BatteryTests.k(far.east(i)), BusTier.TIER_1);
        index().fill(BatteryTests.k(far), 3_200);
        index().link(group(far.east(20)).members(), n.getId(), player.getUUID());
        check("unloaded: one battery over three chunks", group(far).size() == 32 && BatteryTests.pool(n) == 3_200, group(far).size());
        check("unloaded: loads nothing", w.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "");
        BatteryIndex copy = BatteryIndex.load(index().save(new CompoundTag()));
        check("unloaded: the same after a restart", copy.group(BatteryTests.k(far)).size() == 32 && copy.group(BatteryTests.k(far)).energy() == 3_200, "");
        for (int i = 0; i < 32; i++) index().remove(BatteryTests.k(far.east(i)));
    }

    private static void nodes() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        for (int i = 0; i < 4; i++) BatteryTests.bat(p.offset(i % 2, i / 2, 0), 2, 1_000, n);
        BatteryTests.bat(p.east(4), 2, 0, n);
        var nodes = NodeNetworking.nodes(server, n);
        check("nodes: joined batteries are one", nodes.size() == 2 && nodes.stream().anyMatch(node -> node.count() == 4 && node.port().pos().equals(p)) && nodes.stream().anyMatch(node -> node.count() == 1), nodes);
        try {
            var viewer = NodeTests.viewer((ServerPlayer) player, new NetworkControllerMenu(1, (NetworkLinked) w.getBlockEntity(p.above().east()), List.of(TransferType.ENERGY), 1, x -> true));
            var entry = (com.github.drewchase.fabric.transpo.network.NodePackets.NodeEntry) NodeTests.m("entry").invoke(null, nodes.stream().filter(node -> node.count() == 4).findFirst().orElseThrow(), n, viewer);
            check("nodes: it is here from any of its blocks", entry.here() && entry.count() == 4, entry);
            NodeTests.m("rename").invoke(null, new com.github.drewchase.fabric.transpo.network.NodePackets.RenameNode(n.getId(), entry.id(), "Bank"), viewer);
        } catch (Exception e) {
            check("nodes: entry", false, e);
        }
        check("nodes: the name is for all of it", NodeIndex.get(server).name(BatteryTests.k(p.above().east())).equals("Bank") && NodeIndex.get(server).name(BatteryTests.k(p.east(4))).isEmpty(), "");
        block(p.east(4)).unlink(TransferType.ENERGY);
        eq("nodes: none for what left", 1, NodeNetworking.nodes(server, n).size());
    }

    /** Batteries of an older version do not know what they join, and find it out by themselves. */
    private static void oldWorld() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        BatteryTests.bat(p, 1, 900_000, null);
        BatteryTests.bat(p.east(), 1, 0, null);
        BatteryTests.bat(p.east(2), 1, 0, null);
        index().link(BatteryTests.k(p), n.getId(), player.getUUID());
        index().link(BatteryTests.k(p.east()), n.getId(), player.getUUID());
        at(25, () -> once(() -> shows(p, Direction.EAST) && shows(p.east(), Direction.WEST), 600, () -> {
            check("old: the same network joins", shows(p, Direction.EAST) && shows(p.east(), Direction.WEST), w.getBlockState(p));
            check("old: without a network it stays apart", shows(p.east(2)) && network(p.east(2)) == null, w.getBlockState(p.east(2)));
            eq("old: no energy moves", 900_000 - (900_000 - BatteryTests.pool(n)), BatteryTests.pool(n));
        }));
    }

    /** What a player does who sneaks and uses an item of another tier. */
    private static void convert(ServerPlayer who, BlockPos pos, Block held, int count, boolean all) {
        convert(who, pos, new ItemStack(held, count), all);
    }

    private static void convert(ServerPlayer who, BlockPos pos, ItemStack held, boolean all) {
        who.getInventory().clearContent();
        // The players that Forge makes up ignore teleports.
        who.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 2.5);
        who.setItemInHand(InteractionHand.MAIN_HAND, held);
        try {
            Method method = BusNetworking.class.getDeclaredMethod("convert", ServerPlayer.class, BlockPos.class, boolean.class);
            method.setAccessible(true);
            method.invoke(null, who, pos, all);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
            check("convert", false, e);
        }
    }

    private static int has(ServerPlayer who, Block block) {
        return who.getInventory().countItem(block.asItem());
    }

    private static void upgradeOne() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        ServerPlayer who = someone("upgrader");
        for (int i = 0; i < 3; i++) BatteryTests.bat(p.east(i), 1, 200_000, null);
        block(p).link(n, player);
        NodeIndex.get(server).rename(group(p), "Vault");
        convert(who, p.east(), battery(3), 2, false);
        check("upgrade: only that block", w.getBlockState(p.east()).is(battery(3)) && w.getBlockState(p).is(battery(1)) && group(p).size() == 1, w.getBlockState(p.east()));
        check("upgrade: energy, network and name stay", BatteryTests.pool(n) == 600_000 && n.getId().equals(network(p.east())) && NodeIndex.get(server).name(BatteryTests.k(p.east())).equals("Vault"), BatteryTests.pool(n));
        eq("upgrade: capacity grows", 2 * BatteryIndex.capacity(BusTier.TIER_1) + BatteryIndex.capacity(BusTier.TIER_3), index().pool(n.getId()).getCapacity());
        check("upgrade: uses one and gives the old one back", has(who, battery(3)) == 1 && has(who, battery(1)) == 1, has(who, battery(3)) + " " + has(who, battery(1)));
        check("upgrade: what comes back is empty", Game.block(ToolTests.take(who, battery(1).asItem())).isEmpty(), "");
        at(30, () -> check("upgrade: still there later", index().tier(BatteryTests.k(p.east())) == BusTier.TIER_3 && BatteryTests.pool(n) == 600_000 && charge(p.east()) > 0, index().tier(BatteryTests.k(p.east()))));
    }

    private static void upgradeAll() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        ServerPlayer who = someone("upgrader");
        for (int i = 0; i < 5; i++) BatteryTests.bat(p.east(i), 1, 100_000, null);
        block(p).link(n, player);
        convert(who, p, battery(2), 3, true);
        check("upgrade all: as many as there are items, the nearest first", w.getBlockState(p.east(2)).is(battery(2)) && w.getBlockState(p.east(3)).is(battery(1)) && group(p).size() == 3 && group(p.east(4)).size() == 2, group(p).size());
        check("upgrade all: items", has(who, battery(2)) == 0 && has(who, battery(1)) == 3, has(who, battery(1)));
        eq("upgrade all: energy stays", 500_000, BatteryTests.pool(n));
        convert(who, p.east(4), battery(2), 9, true);
        check("upgrade all: the rest joins", group(p).size() == 5 && has(who, battery(2)) == 7 && BatteryTests.pool(n) == 500_000, group(p).size());
        check("upgrade all: it shows", shows(p.east(2), Direction.EAST, Direction.WEST), w.getBlockState(p.east(2)));
        // Without a network each keeps its own energy.
        BlockPos q = p.south(3);
        for (int i = 0; i < 2; i++) BatteryTests.bat(q.east(i), 1, 50_000, null);
        convert(who, q, battery(4), 2, true);
        eq("upgrade all: also without a network", 100_000, group(q).energy());
        ServerPlayer owner = someone("owner");
        BatteryTests.bat(q.south(3), 1, 0, null);
        block(q.south(3)).link(closed(owner), owner);
        convert(who, q.south(3), battery(2), 1, false);
        check("upgrade all: not on a network that is closed to the player", w.getBlockState(q.south(3)).is(battery(1)) && has(who, battery(2)) == 1, w.getBlockState(q.south(3)));
    }

    private static void downgrade() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        ServerPlayer who = someone("downgrader");
        long small = BatteryIndex.capacity(BusTier.TIER_1), large = BatteryIndex.capacity(BusTier.TIER_2);
        for (int i = 0; i < 3; i++) BatteryTests.bat(p.east(i), 2, 0, n);
        index().pool(n.getId()).set(large + 2 * small);
        convert(who, p, battery(1), 3, true);
        check("downgrade: only as many as the energy leaves room for", w.getBlockState(p).is(battery(1)) && w.getBlockState(p.east()).is(battery(1)) && w.getBlockState(p.east(2)).is(battery(2)), "");
        eq("downgrade: energy stays", large + 2 * small, BatteryTests.pool(n));
        convert(who, p.east(2), battery(1), 1, false);
        check("downgrade: refused when it is full", w.getBlockState(p.east(2)).is(battery(2)) && has(who, battery(1)) == 1, has(who, battery(1)));
        BlockPos q = p.south(3);
        BatteryTests.bat(q, 2, small + 1, null);
        convert(who, q, battery(1), 1, false);
        check("downgrade: refused without a network as well", w.getBlockState(q).is(battery(2)) && group(q).energy() == small + 1, "");
    }

    /** An item that holds something is never used up, or its contents would be gone. */
    private static void filledItems() {
        BlockPos p = next();
        ServerPlayer who = someone("carrier");
        BatteryTests.bat(p, 1, 10, null);
        convert(who, p, holding(2, 5_000, null, ""), false);
        check("filled: a filled battery is not used", w.getBlockState(p).is(battery(1)) && has(who, battery(2)) == 1, w.getBlockState(p));
        who.getInventory().add(new ItemStack(battery(2)));
        try {
            Method method = BusNetworking.class.getDeclaredMethod("convert", ServerPlayer.class, BlockPos.class, boolean.class);
            method.setAccessible(true);
            method.invoke(null, who, p, false);
        } catch (ReflectiveOperationException e) {
            check("filled", false, e);
        }
        CompoundTag left = Game.block(ToolTests.take(who, battery(2).asItem()));
        check("filled: an empty one beside it is", w.getBlockState(p).is(battery(2)) && left != null && left.getLong("Energy") == 5_000, left);
    }

    private static TankBlockEntity tankAt(BlockPos pos) {
        return (TankBlockEntity) w.getBlockEntity(pos);
    }

    private static void tank(BlockPos pos, int tier, long amount) {
        w.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(tank(tier).defaultBlockState(), w, pos));
        if (amount > 0) tankAt(pos).replaceContent(FluidKey.of(Fluids.WATER), amount);
    }

    private static void tanks() {
        BlockPos p = next();
        ServerPlayer who = someone("plumber");
        for (int i = 0; i < 3; i++) tank(p.above(i), 1, i < 2 ? BUCKET * (i + 1) : 0);
        convert(who, p, tank(2), 1, false);
        check("tank: changes and keeps its fluid", w.getBlockState(p).is(tank(2)) && tankAt(p).amount() == BUCKET && tankAt(p).fluid().equals(FluidKey.of(Fluids.WATER)), tankAt(p).amount());
        check("tank: leaves the group", tankAt(p).group().size() == 1 && tankAt(p.above()).group().size() == 2 && !w.getBlockState(p.above()).getValue(TankBlock.side(Direction.DOWN)), w.getBlockState(p.above()));
        check("tank: gives the old one back", has(who, tank(1)) == 1 && has(who, tank(2)) == 0, has(who, tank(1)));
        convert(who, p.above(2), tank(2), 5, true);
        check("tank: all joined ones change and join it", tankAt(p).group().size() == 3 && has(who, tank(2)) == 3 && w.getBlockState(p.above()).getValue(TankBlock.side(Direction.DOWN)), tankAt(p).group().size());
        eq("tank: nothing is lost", 3 * BUCKET, tankAt(p).group().getAmount());
        at(10, () -> once(() -> tankAt(p).amount() == 3 * BUCKET, 600, () -> check("tank: it sinks to the bottom", tankAt(p).amount() == 3 * BUCKET && tankAt(p.above()).amount() == 0, tankAt(p).amount())));
    }

    private static void tankDowngrade() {
        BlockPos p = next();
        ServerPlayer who = someone("plumber");
        long small = ((TankBlock) tank(1)).capacity();
        tank(p, 2, small + BUCKET);
        tank(p.above(), 2, 0);
        convert(who, p, tank(1), 1, false);
        check("tank: refused when it is too full", w.getBlockState(p).is(tank(2)) && has(who, tank(1)) == 1, w.getBlockState(p));
        convert(who, p, tank(1), 2, true);
        check("tank: both together have room", w.getBlockState(p).is(tank(1)) && w.getBlockState(p.above()).is(tank(1)) && tankAt(p).group().getAmount() == small + BUCKET, tankAt(p).group().getAmount());
        at(10, () -> once(() -> tankAt(p).amount() == small, 600, () -> check("tank: and share it", tankAt(p).amount() == small && tankAt(p.above()).amount() == BUCKET, tankAt(p).amount() + " " + tankAt(p.above()).amount())));
    }

    /** A thousand blocks have to stay cheap. */
    private static void many() {
        BlockPos p = next();
        Network n = net(TransferType.ENERGY);
        long start = System.nanoTime();
        for (int i = 0; i < 1000; i++) w.setBlock(p.offset(i % 10, i / 100, i / 10 % 10), battery(4).defaultBlockState(), 2);
        long placed = System.nanoTime();
        block(p).link(n, player);
        long linked = System.nanoTime();
        index().pool(n.getId()).set(group(p).capacity() / 2);
        check("many: a thousand are one", group(p).size() == 1000, group(p).size());
        at(61, () -> {
            long before = System.nanoTime();
            for (GlobalPos member : group(p).members()) ((NetworkBatteryBlockEntity) w.getBlockEntity(member.pos())).refresh();
            long refreshed = System.nanoTime();
            w.removeBlock(p.offset(5, 5, 5), false);
            group(p);
            long broken = System.nanoTime();
            System.out.printf("RIG many ms: place %.1f, link %.1f, look at all %.2f, break one %.2f%n", (placed - start) / 1e6, (linked - placed) / 1e6, (refreshed - before) / 1e6, (broken - refreshed) / 1e6);
            check("many: half full", charge(p.above(4)) == 8 && charge(p.above(5)) == 0, charge(p.above(5)));
            eq("many: one less", 999, group(p).size());
            GlobalPos root = group(p).root();
            check("many: the lowest corner stands for it", root.pos().equals(p), root);
        });
    }
}
