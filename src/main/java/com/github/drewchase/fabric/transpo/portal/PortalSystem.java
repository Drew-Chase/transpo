package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.block.EntityPortalBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalControllerBlock;
import com.github.drewchase.fabric.transpo.block.EntityPortalPartBlock;
import com.github.drewchase.fabric.transpo.block.entity.EntityPortalControllerBlockEntity;
import com.github.drewchase.fabric.transpo.bus.BusSystem;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.menu.EntityPortalMenu;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex.Port;
import com.github.drewchase.fabric.transpo.persistence.ControllerIndex;
import com.github.drewchase.fabric.transpo.persistence.NodeIndex;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TranspoNetworks;
import com.github.drewchase.fabric.transpo.platform.Events;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** Forms and clears portals, keeps their surface painted, and knows how destinations connect them. Server only. */
public final class PortalSystem {
    private static final int PAINT_TICKS = 20;
    /** The easiest to tell apart come first. */
    private static final List<DyeColor> COLORS = List.of(DyeColor.RED, DyeColor.LIME, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.ORANGE, DyeColor.CYAN, DyeColor.MAGENTA, DyeColor.WHITE,
            DyeColor.BROWN, DyeColor.PINK, DyeColor.LIGHT_BLUE, DyeColor.GREEN, DyeColor.PURPLE, DyeColor.BLACK, DyeColor.GRAY, DyeColor.LIGHT_GRAY);
    private static final int REACH = PortalShape.LARGEST + 2;

    private static @Nullable PortalSystem instance;

    private final MinecraftServer server;
    private final PortalTravel travel;
    private Iterator<Portal> audit = Collections.emptyIterator();

    private PortalSystem(MinecraftServer server) {
        this.server = server;
        travel = new PortalTravel(server);
    }

    public static void register() {
        Events.serverTick(server -> get(server).tick());
        Events.serverStopped(server -> instance = null);
    }

    public static PortalSystem get(MinecraftServer server) {
        if (instance == null || instance.server != server) instance = new PortalSystem(server);
        return instance;
    }

    public PortalTravel travel() {
        return travel;
    }

    private void tick() {
        travel.tick();
        PortalIndex index = PortalIndex.get(server);
        if (!audit.hasNext()) audit = List.copyOf(index.all()).iterator();
        if (audit.hasNext()) audit(audit.next());
        if (server.getTickCount() % PAINT_TICKS != 0) return;
        Map<UUID, Optional<Portal>> exits = new HashMap<>();
        for (Portal portal : index.all()) paint(portal, network -> exits.computeIfAbsent(network, id -> Optional.ofNullable(exit(id))).orElse(null));
    }

    /** Catches what changed without telling the blocks, such as an edited world. */
    private void audit(Portal portal) {
        ServerLevel level = level(portal);
        BlockPos pos = portal.controller().pos();
        LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || PortalIndex.get(server).portal(portal.controller()) != portal) return;
        if (!(chunk.getBlockState(pos).getBlock() instanceof EntityPortalControllerBlock)) remove(level, pos);
        else if (portal.shape() != null && PortalFinder.loaded(level, portal.shape()) && !portal.shape().equals(PortalFinder.check(level, portal.shape()))) collapse(level, portal);
    }

    public @Nullable ServerLevel level(Portal portal) {
        return server.getLevel(portal.controller().dimension());
    }

    /** A block that may be part of a frame was placed. */
    public static void partPlaced(ServerLevel level, BlockPos pos) {
        for (Portal portal : List.copyOf(PortalIndex.get(level.getServer()).all())) {
            BlockPos controller = portal.controller().pos();
            if (portal.shape() != null || portal.controller().dimension() != level.dimension()) continue;
            if (Math.abs(controller.getX() - pos.getX()) > REACH || Math.abs(controller.getY() - pos.getY()) > REACH || Math.abs(controller.getZ() - pos.getZ()) > REACH) continue;
            get(level.getServer()).form(level, portal);
        }
    }

    /** A part of a frame, or of the surface, is gone. */
    public static void partRemoved(ServerLevel level, BlockPos pos) {
        PortalIndex index = PortalIndex.get(level.getServer());
        for (Portal portal = index.at(level.dimension(), pos); portal != null; portal = index.at(level.dimension(), pos)) get(level.getServer()).collapse(level, portal);
    }

    public boolean form(ServerLevel level, Portal portal) {
        if (portal.shape() != null) return true;
        PortalShape shape = PortalFinder.find(level, portal.controller().pos());
        if (shape == null) return false;
        PortalIndex.get(server).setShape(portal, shape);
        portal.painted = null;
        paint(portal);
        join(level, shape);
        level.playSound(null, Vanilla.blockAt(shape.center()), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1, 0.8F);
        return true;
    }

    private void collapse(ServerLevel level, Portal portal) {
        PortalShape shape = portal.shape();
        if (shape == null) return;
        // Forgotten first, so the blocks removed here do not come back to this.
        PortalIndex.get(server).setShape(portal, null);
        join(level, shape);
        for (BlockPos pos : shape.opening()) {
            // What is left in an unloaded chunk removes itself.
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof EntityPortalBlock) level.removeBlock(pos, false);
        }
    }

    /** Makes the frame look like one piece while it belongs to a finished portal, and like single blocks again after that. */
    private void join(ServerLevel level, PortalShape shape) {
        List<PortalShape> finished = PortalIndex.get(server).all().stream().filter(portal -> portal.controller().dimension() == level.dimension())
                .map(Portal::shape).filter(Objects::nonNull).filter(other -> other.bounds().inflate(1).intersects(shape.bounds().inflate(1))).toList();
        for (BlockPos pos : shape.frame()) {
            if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof EntityPortalPartBlock)) continue;
            BlockState state = level.getBlockState(pos);
            BlockState joined = state;
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                // Network controllers keep their own look, so the frame ends at them.
                boolean joins = finished.stream().anyMatch(other -> other.isFrame(pos) && other.isFrame(next)) && level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof EntityPortalPartBlock;
                joined = joined.setValue(EntityPortalPartBlock.side(direction), joins);
            }
            if (joined != state) level.setBlock(pos, joined, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** Closes a portal until someone clicks its frame. False if its dimension is gone. */
    public boolean close(Portal portal) {
        ServerLevel level = level(portal);
        if (level == null) return false;
        PortalShape shape = portal.shape();
        // So nothing of the surface stays behind.
        if (shape != null) for (BlockPos pos : shape.opening()) level.getChunk(pos);
        collapse(level, portal);
        return true;
    }

    /** Forgets the portal of a controller block that is gone. */
    public void remove(ServerLevel level, BlockPos pos) {
        PortalIndex index = PortalIndex.get(server);
        Portal portal = index.portal(ControllerIndex.key(level, pos));
        if (portal == null) return;
        collapse(level, portal);
        ControllerIndex.get(server).unlink(port(portal));
        NodeIndex.remove(level, pos);
        index.remove(portal);
    }

    private void paint(Portal portal) {
        paint(portal, this::exit);
    }

    /** Shows the color of the portal this one leads to, or its own if it leads to none or to several. */
    private void paint(Portal portal, Function<UUID, Portal> exits) {
        PortalShape shape = portal.shape();
        ControllerLink link = link(portal);
        Portal to = portal.routing() == Routing.PICKED ? picked(portal) : link != null && link.mode() == ControllerMode.INPUT ? exits.apply(link.network()) : null;
        DyeColor color = color(to == null ? portal : to);
        ServerLevel level = level(portal);
        if (shape == null || portal.painted == color || level == null || !PortalFinder.loaded(level, shape)) return;
        portal.painted = color;
        BlockState surface = TranspoRegistries.ENTITY_PORTAL.defaultBlockState().setValue(EntityPortalBlock.AXIS, shape.axis()).setValue(EntityPortalBlock.COLOR, color);
        for (BlockPos pos : shape.opening()) level.setBlock(pos, surface, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** The color that stands for a portal. Linked portals without one get one that is still free. */
    public DyeColor color(Portal portal) {
        Network network = portal.color() == null ? destination(portal) : null;
        if (network != null) {
            portal.assignColor(freeColor(portal, network));
            PortalIndex.get(server).setDirty();
        }
        return portal.color() == null ? Portal.DEFAULT_COLOR : portal.color();
    }

    /** The color the fewest portals of the destination have. The exit gets the one of the destination if it can. */
    private DyeColor freeColor(Portal portal, Network network) {
        int[] uses = new int[DyeColor.values().length];
        for (Portal other : linked(network.getId(), null)) if (other != portal && other.color() != null) uses[other.color().ordinal()]++;
        ControllerLink link = link(portal);
        if (link != null && link.mode() == ControllerMode.OUTPUT && uses[network.getColor().ordinal()] == 0) return network.getColor();
        DyeColor best = network.getColor();
        // The entrances leave the color of the destination to its exit while others are free.
        int fewest = uses[best.ordinal()] + 1;
        for (DyeColor color : COLORS) {
            if (color == network.getColor() || uses[color.ordinal()] >= fewest) continue;
            best = color;
            fewest = uses[color.ordinal()];
        }
        return best;
    }

    private boolean isTaken(Portal portal, UUID network) {
        return linked(network, null).stream().anyMatch(other -> other != portal && other.color() == portal.color());
    }

    /** Call after changing the settings of a portal. */
    public void changed(Portal portal) {
        PortalIndex.get(server).setDirty();
        paint(portal);
    }

    public static Port port(Portal portal) {
        return new Port(portal.controller(), TransferType.ENTITY);
    }

    public @Nullable ControllerLink link(Portal portal) {
        return ControllerIndex.get(server).get(port(portal));
    }

    public @Nullable Network destination(Portal portal) {
        ControllerLink link = link(portal);
        return link == null ? null : TranspoNetworks.get(server).network(link.network());
    }

    /** Links a portal. It becomes the exit if the destination has none, and an entrance otherwise. */
    public void link(Portal portal, Network network, Player player) {
        Portal exit = exit(network.getId());
        link(portal, network, player, exit == null || exit == portal ? ControllerMode.OUTPUT : ControllerMode.INPUT);
    }

    public void link(Portal portal, Network network, Player player, ControllerMode mode) {
        ControllerLink before = link(portal);
        ControllerIndex.get(server).link(port(portal), new ControllerLink(network.getId(), player.getUUID(), mode, TransferOrder.ROUND_ROBIN));
        boolean moved = before == null || !before.network().equals(network.getId());
        // One a player chose stays, even if it is not the only one.
        if (portal.color() == null || !portal.isColorChosen() && (moved || isTaken(portal, network.getId()))) portal.assignColor(freeColor(portal, network));
        PortalIndex.get(server).setDirty();
        paint(portal);
    }

    public @Nullable Portal exit(UUID network) {
        return linked(network, ControllerMode.OUTPUT).stream().findFirst().orElse(null);
    }

    /** The portal this one was set to lead to, or null if it is gone or no longer has the same destination. */
    public @Nullable Portal picked(Portal portal) {
        Portal target = portal.target() == null ? null : PortalIndex.get(server).portal(portal.target());
        ControllerLink link = link(portal);
        ControllerLink other = target == null || target == portal ? null : link(target);
        return link == null || other == null || !link.network().equals(other.network()) ? null : target;
    }

    public List<Portal> entrances(UUID network) {
        return linked(network, ControllerMode.INPUT);
    }

    /** The portals of a destination, of one mode or, with null, all. */
    private List<Portal> linked(UUID network, @Nullable ControllerMode mode) {
        ControllerIndex controllers = ControllerIndex.get(server);
        PortalIndex index = PortalIndex.get(server);
        List<Portal> portals = new ArrayList<>();
        for (Port port : controllers.controllers(network)) {
            Portal portal = mode == null || controllers.get(port).mode() == mode ? index.portal(port.block()) : null;
            if (portal != null) portals.add(portal);
        }
        return portals;
    }

    /** The energy one trip takes. */
    public static int cost(Portal from, Portal to) {
        if (from.controller().dimension() != to.controller().dimension()) return Settings.PORTAL_MAX_COST.asInt();
        double distance = Math.sqrt(from.controller().pos().distSqr(to.controller().pos()));
        return (int) Math.min(Settings.PORTAL_MAX_COST.get(), Settings.PORTAL_BASE_COST.get() + (long) (distance * Settings.PORTAL_BLOCK_COST.get()));
    }

    /** Whether the player may break this block, as far as portals are concerned. */
    public static boolean mayBreak(ServerLevel level, BlockPos pos, Player player) {
        PortalIndex index = PortalIndex.get(level.getServer());
        Portal portal = index.at(level.dimension(), pos);
        if (portal == null) portal = index.portal(ControllerIndex.key(level, pos));
        return portal == null || portal.canUse(player);
    }

    /** A player clicked a part of a frame. */
    public InteractionResult use(ServerLevel level, BlockPos pos, Player player) {
        PortalIndex index = PortalIndex.get(server);
        if (index.at(level.dimension(), pos) == null) partPlaced(level, pos);
        Portal portal = index.at(level.dimension(), pos);
        if (portal == null) {
            Vanilla.tell(player, PortalFinder.diagnose(level, pos).copy().withStyle(ChatFormatting.YELLOW));
        } else if (!portal.canUse(player)) {
            BusSystem.deny(player);
        } else if (level.getBlockEntity(portal.controller().pos()) instanceof EntityPortalControllerBlockEntity controller) {
            player.openMenu(new EntityPortalMenu.Factory(controller, portal, pos.immutable()));
        }
        return InteractionResult.CONSUME;
    }
}
