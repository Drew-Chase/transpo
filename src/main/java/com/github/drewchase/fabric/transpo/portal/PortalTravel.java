package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.compat.ChunkTicket;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalTrip;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalWait;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.platform.Travel;
import com.github.drewchase.fabric.transpo.storage.Moves;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Moves what stays in a portal to the other end. Travelers wait inside first, and any portal refuses them for a while after a
 * trip. It runs after the tick, when nothing is in the middle of moving.
 */
public final class PortalTravel {
    public static final TagKey<EntityType<?>> BLOCKED = TagKey.create(Registries.ENTITY_TYPE, Transpo.id("portal_blocked"));

    /** Loads the other end and lets whatever arrives walk away from it. */
    private static final ChunkTicket TICKET = new ChunkTicket("transpo_portal", 100);
    private static final int TICKET_RADIUS = 3;
    /** Items on the ground check their surroundings only every fourth tick. */
    private static final int FORGET_TICKS = 10;
    /** Since Minecraft 26.1, items at rest repeat their last step up to three times, also after a trip has taken them away from it. */
    private static final int REPEATED_TICKS = 4;
    private static final int RETRY_TICKS = 20;
    private static final int SECOND = 20;
    /** How long before the trip the other end starts to load. */
    private static final int PRELOAD_TICKS = 40;
    /** Something this young was inside when it loaded, so it did not walk in. */
    private static final int LOADED_AGE = 1;
    private static final int LOADED_PLAYER_AGE = 5;
    private static final int MAX_DROP = 3;

    private final MinecraftServer server;
    private final Map<UUID, Visit> visits = new HashMap<>();
    /** The tick from which on portals take a traveler again. */
    private final Map<UUID, Integer> cooldowns = new HashMap<>();

    PortalTravel(MinecraftServer server) {
        this.server = server;
    }

    /** Called for each surface block an entity touches. */
    public void enter(Portal portal, Entity entity) {
        Entity root = entity.getRootVehicle();
        if (root.isRemoved() || entity.isSpectator()) return;
        int now = server.getTickCount();
        Visit visit = visits.get(root.getUUID());
        if (visit != null && (visit.portal == portal || isInside(root, visit.portal))) {
            visit.seen = now;
            return;
        }
        if (visit != null && visit.origin == portal && now - visit.entered <= REPEATED_TICKS && !isInside(root, portal)) return;
        boolean loaded = visit == null && root.tickCount <= (root instanceof Player ? LOADED_PLAYER_AGE : LOADED_AGE);
        if (visit != null) visit.stop();
        visits.put(root.getUUID(), new Visit(portal, loaded ? null : root, null, now));
    }

    void tick() {
        int now = server.getTickCount();
        if (!cooldowns.isEmpty()) cooldowns.values().removeIf(end -> end <= now);
        if (visits.isEmpty()) return;
        for (Map.Entry<UUID, Visit> entry : List.copyOf(visits.entrySet())) {
            Visit visit = entry.getValue();
            // An earlier trip of this tick may have replaced it.
            if (visits.get(entry.getKey()) != visit || (visit.root == null ? !hasLeft(entry.getKey(), visit, now) : keepWaiting(visit, now))) continue;
            visit.stop();
            visits.remove(entry.getKey(), visit);
        }
    }

    /** Whether an arrival is out of the portal, so it can travel again. It may have stopped ticking inside. */
    private boolean hasLeft(UUID id, Visit visit, int now) {
        if (now - visit.seen <= FORGET_TICKS) return false;
        ServerLevel level = PortalSystem.get(server).level(visit.portal);
        Entity entity = level == null ? null : level.getEntity(id);
        return entity == null || !isInside(entity, visit.portal);
    }

    private static boolean isInside(Entity entity, Portal portal) {
        return portal.shape() != null && entity.level().dimension() == portal.controller().dimension() && entity.getBoundingBox().intersects(portal.shape().bounds());
    }

    /** Goes on with someone who stands in a portal. False once that is over, because they left or are at the other end. */
    private boolean keepWaiting(Visit visit, int now) {
        Entity root = visit.root;
        if (!root.isAlive() || root.isPassenger() || visit.portal.shape() == null) return false;
        // What is fast can be through already in the tick it entered, which counts without a wait.
        if (now != visit.entered && !isInside(root, visit.portal)) return false;
        if (now < visit.retry) return true;
        int cooldown = root.getSelfAndPassengers().mapToInt(member -> cooldowns.getOrDefault(member.getUUID(), now) - now).max().orElse(0);
        if (cooldown > 0) {
            visit.stop();
            visit.retry = now + Math.min(cooldown, SECOND);
            tell(root, Component.translatable("message.transpo.portal.cooldown", Mth.positiveCeilDiv(cooldown, SECOND)));
            return true;
        }
        int wait = visit.portal.delay() * SECOND;
        Route route = null;
        if (!visit.waiting) {
            route = route(visit.portal, root);
            if (route.problem == null) visit.start(now, wait);
        }
        int left = visit.since + wait - now;
        if (visit.waiting && left > 0) {
            if (left == Math.min(wait, PRELOAD_TICKS)) {
                if (route == null) route = route(visit.portal, root);
                if (route.problem == null) load(route);
            }
            return true;
        }
        if (route == null) route = route(visit.portal, root);
        Result result = route.problem == null ? travel(visit.portal, root, route) : route.problem;
        if (result == Result.DONE) return false;
        if (result == Result.LOADING) return true;
        visit.stop();
        visit.retry = now + RETRY_TICKS;
        tell(root, Component.translatable("message.transpo.portal." + result.name().toLowerCase(Locale.ROOT)));
        return true;
    }

    private static void tell(Entity root, MutableComponent message) {
        players(root).forEach(player -> Vanilla.tell(player, message.withStyle(ChatFormatting.RED)));
    }

    private static List<ServerPlayer> players(Entity root) {
        return root.getSelfAndPassengers().filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast).toList();
    }

    /** Where a trip would go now, or what is in its way. */
    private Route route(Portal from, Entity root) {
        PortalSystem system = PortalSystem.get(server);
        ServerLevel level = system.level(from);
        if (!Settings.PORTALS.on()) return Route.no(Result.TURNED_OFF);
        if (from.shape() == null || level == null || root.level() != level) return Route.no(Result.CLOSED);
        List<Entity> party = root.getSelfAndPassengers().toList();
        for (Entity member : party) {
            if (member instanceof Player ? !Settings.PORTAL_PLAYERS.on() : !Settings.PORTAL_ENTITIES.on()) return Route.no(member instanceof Player ? Result.PLAYERS_OFF : Result.ENTITIES_OFF);
            // The game says no for everything mounted. They get off before they are moved, so it does not count here.
            boolean mounted = member.isPassenger() || member.isVehicle();
            //? if >=1.21 {
            /*boolean stays = !member./^? if >=1.21.2 {^//^canTeleport^//^?} else {^/canChangeDimensions/^?}^/(level, level);
            *///?} else
            boolean stays = !member.canChangeDimensions();
            if (!mounted && stays || member.getType().builtInRegistryHolder().is(BLOCKED) || !from.admits(member)) return Route.no(Result.NOT_ALLOWED);
        }
        ControllerLink link = system.link(from);
        if (link == null) return Route.no(Result.NOT_LINKED);
        boolean picked = from.routing() == Routing.PICKED;
        boolean entering = link.mode() == ControllerMode.INPUT;
        Portal to = picked ? system.picked(from) : entering ? system.exit(link.network()) : wayBack(system, from, party, link.network());
        if (to == null) return Route.no(picked ? Result.NOT_PICKED : entering ? Result.NO_EXIT : Result.NO_RETURN);
        ServerLevel destination = system.level(to);
        if (to.shape() == null || destination == null) return Route.no(Result.CLOSED);
        if (destination != level && !Settings.BETWEEN_DIMENSIONS.on()) return Route.no(Result.DIMENSIONS_OFF);
        int cost = PortalSystem.cost(from, to);
        PortalPower power = PortalPower.of(level, from.shape());
        if (power.stored() < cost) return Route.no(Result.NO_ENERGY);
        return new Route(null, to, destination, link.network(), power, cost, party, entering && to == system.exit(link.network()));
    }

    /** Puts a player in front of a portal, for free. False if its dimension is gone. */
    public boolean bring(ServerPlayer player, Portal portal) {
        ServerLevel level = PortalSystem.get(server).level(portal);
        if (level == null) return false;
        PortalShape shape = portal.shape();
        BlockPos center = shape == null ? portal.controller().pos() : Vanilla.blockAt(shape.center());
        TICKET.load(level, new ChunkPos(center.getX() >> 4, center.getZ() >> 4), TICKET_RADIUS);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z);
        // Whatever they waited for is over.
        showWait(player, 0);
        player.stopRiding();
        Arrival arrival = shape == null ? Arrival.beside(center, level, player) : Arrival.find(shape, shape, level, List.of(player));
        if (shape != null) visits.put(player.getUUID(), new Visit(portal, null, null, server.getTickCount()));
        Entity arrived = Travel.teleport(player, level, arrival.pos, Vec3.ZERO, arrival.yaw(player.getYRot()), player.getXRot());
        if (arrived != null) arrived.fallDistance = 0;
        return true;
    }

    private static void load(Route route) {
        BlockPos center = Vanilla.blockAt(route.to.shape().center());
        TICKET.load(route.destination, new ChunkPos(center.getX() >> 4, center.getZ() >> 4), TICKET_RADIUS);
    }

    private Result travel(Portal from, Entity root, Route route) {
        load(route);
        if (!PortalFinder.loaded(route.destination, route.to.shape())) return Result.LOADING;
        if (!route.power.spend(server, route.cost)) return Result.NO_ENERGY;
        // Only an exit asks where someone came from.
        if (route.toExit) for (Entity member : route.party) PortalIndex.get(server).remember(member, route.to.controller(), from.controller());
        record(route.network, from, route.to, route.party);
        players(root).forEach(player -> Packets.send(player, new PortalTrip()));
        if (from.cooldown() > 0) for (Entity member : route.party) cooldowns.put(member.getUUID(), server.getTickCount() + from.cooldown() * SECOND);
        move(route.party, from, (ServerLevel) root.level(), route.to, route.destination);
        return Result.DONE;
    }

    /** Shows a player the wait for a trip, or ends that with zero. */
    private static void showWait(ServerPlayer player, int ticks) {
        Packets.send(player, new PortalWait(ticks));
    }

    /** The entrance the travelers last used. Without one, the only entrance there is. */
    private @Nullable Portal wayBack(PortalSystem system, Portal exit, List<Entity> party, UUID network) {
        List<Portal> entrances = system.entrances(network);
        PortalIndex index = PortalIndex.get(server);
        for (Entity member : party) {
            GlobalPos entrance = index.entranceOf(member, exit.controller());
            Portal portal = entrance == null ? null : index.portal(entrance);
            if (portal != null && entrances.contains(portal)) return portal;
        }
        return entrances.size() == 1 ? entrances.get(0) : null;
    }

    private void record(UUID network, Portal from, Portal to, List<Entity> party) {
        Entity traveler = party.stream().filter(Player.class::isInstance).findFirst().orElse(party.get(0));
        long time = server.overworld().getGameTime();
        String name = traveler.getName().getString();
        from.setLastTrip(new Portal.Trip(name, time, false));
        to.setLastTrip(new Portal.Trip(name, time, true));
        PortalIndex.get(server).setDirty();
        TransferHistory history = TransferHistory.get(server);
        history.recordOutput(network, 1);
        history.record(network, PortalSystem.port(from), 1);
        history.record(network, PortalSystem.port(to), 1);
    }

    private void move(List<Entity> party, Portal from, ServerLevel level, Portal to, ServerLevel destination) {
        Entity root = party.get(0);
        Arrival arrival = Arrival.find(from.shape(), to.shape(), destination, party);
        Map<Entity, Entity> vehicles = new HashMap<>();
        for (Entity member : party) if (member.getVehicle() != null) vehicles.put(member, member.getVehicle());
        for (int i = party.size() - 1; i > 0; i--) party.get(i).stopRiding();
        level.playSound(null, root.getX(), root.getY(), root.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.5F, 1.2F);
        Map<Entity, Entity> moved = new HashMap<>();
        int now = server.getTickCount();
        for (Entity member : party) {
            visits.put(member.getUUID(), new Visit(to, null, from, now));
            float yaw = arrival.yaw(member.getYRot());
            Entity arrived = Travel.teleport(member, destination, arrival.pos, arrival.speed(member.getDeltaMovement()), yaw, member.getXRot());
            if (arrived == null) continue;
            arrived.fallDistance = 0;
            moved.put(member, arrived);
        }
        // The party is listed from the bottom up, so each vehicle is seated before what rides on it.
        for (Entity member : party) {
            Entity vehicle = moved.get(vehicles.get(member));
            if (vehicle != null && moved.containsKey(member)) moved.get(member).startRiding(vehicle, true/*? if >=1.21.9 {*//*, true*//*?}*/);
        }
        destination.playSound(null, arrival.pos.x, arrival.pos.y, arrival.pos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.5F, 1);
    }

    private enum Result {
        DONE, LOADING, NOT_ALLOWED, NOT_LINKED, NO_EXIT, NO_RETURN, CLOSED, NO_ENERGY, NOT_PICKED,
        TURNED_OFF, PLAYERS_OFF, ENTITIES_OFF, DIMENSIONS_OFF
    }

    /** Without a problem, everything a trip needs. */
    private record Route(@Nullable Result problem, Portal to, ServerLevel destination, UUID network, PortalPower power, int cost, List<Entity> party, boolean toExit) {
        private static Route no(Result problem) {
            return new Route(problem, null, null, null, null, 0, List.of(), false);
        }
    }

    /** Someone in a portal: waiting for a trip, or, without a root, arrived and not to be moved until they step out. */
    private static final class Visit {
        private final Portal portal;
        /** Null for someone who arrived here and has to step out before the next trip. */
        private final @Nullable Entity root;
        /** Where an arrival came from. */
        private final @Nullable Portal origin;
        private final int entered;
        private int seen;
        private int retry;
        private boolean waiting;
        private int since;
        /** Who sees the wait. */
        private List<ServerPlayer> watching = List.of();

        private Visit(Portal portal, @Nullable Entity root, @Nullable Portal origin, int now) {
            this.portal = portal;
            this.root = root;
            this.origin = origin;
            entered = now;
            seen = now;
        }

        private void start(int now, int ticks) {
            waiting = true;
            since = now;
            if (ticks == 0) return;
            watching = players(root);
            watching.forEach(player -> showWait(player, ticks));
        }

        private void stop() {
            waiting = false;
            watching.forEach(player -> showWait(player, 0));
            watching = List.of();
        }
    }

    /** Where travelers appear, and how far they turned on the way. {@code facing} replaces the turn if there is none to measure. */
    private record Arrival(Vec3 pos, float turn, @Nullable Float facing) {
        /** In front of a standing portal, on the side they were heading to, and on the edge of a flat one. Inside if there is no room. */
        private static Arrival find(PortalShape from, PortalShape to, ServerLevel level, List<Entity> party) {
            float width = 0;
            float height = 0;
            for (Entity member : party) {
                width = Math.max(width, member.getBbWidth());
                height = Math.max(height, (float) (member.getBoundingBox().maxY - party.get(0).getY()));
            }
            int side = side(from, party);
            Vec3 center = to.center();
            Vec3 inside = new Vec3(center.x, to.min().getY(), center.z);
            if (to.axis() == Direction.Axis.Y) {
                List<BlockPos> edges = new ArrayList<>(to.frame());
                edges.sort(Comparator.comparingDouble(edge -> edge.distToCenterSqr(center)));
                for (BlockPos edge : edges) {
                    Vec3 pos = Vec3.atBottomCenterOf(edge.above());
                    if (fits(level, pos, width, height)) return new Arrival(pos, 0, null);
                }
                return new Arrival(inside, 0, null);
            }
            int chosen = side;
            Vec3 pos = inside;
            for (int candidate : new int[]{side, -side}) {
                Vec3 front = inside.add(Vec3.atLowerCornerOf(Direction.fromAxisAndDirection(to.axis(), direction(candidate))./*? if >=1.21.2 {*//*getUnitVec3i*//*?} else {*/getNormal/*?}*/()).scale(0.55 + width / 2));
                if (!fits(level, front, width, height) || !hasFloor(level, front, width)) continue;
                chosen = candidate;
                pos = front;
                break;
            }
            float facing = Direction.fromAxisAndDirection(to.axis(), direction(chosen)).toYRot();
            if (from.axis() == Direction.Axis.Y) return new Arrival(pos, 0, facing);
            return new Arrival(pos, facing - Direction.fromAxisAndDirection(from.axis(), direction(side)).toYRot(), null);
        }

        /** At a controller without a finished portal: on top of it or beside it, where there is room and rather a floor. */
        private static Arrival beside(BlockPos controller, ServerLevel level, Entity traveler) {
            List<BlockPos> places = new ArrayList<>(List.of(controller.above()));
            for (int down = 0; down <= 1; down++) for (Direction direction : Direction.Plane.HORIZONTAL) places.add(controller.relative(direction).below(down));
            Vec3 found = null;
            for (BlockPos place : places) {
                Vec3 pos = Vec3.atBottomCenterOf(place);
                if (!fits(level, pos, traveler.getBbWidth(), traveler.getBbHeight())) continue;
                if (hasFloor(level, pos, traveler.getBbWidth())) return new Arrival(pos, 0, null);
                if (found == null) found = pos;
            }
            return new Arrival(found == null ? Vec3.atBottomCenterOf(controller.above()) : found, 0, null);
        }

        /** Which way along the axis the travelers were going. Players move on their own client, so the way they look counts. */
        private static int side(PortalShape from, List<Entity> party) {
            Direction.Axis axis = from.axis();
            Entity player = party.stream().filter(Player.class::isInstance).findFirst().orElse(null);
            double heading = (player != null ? player.getLookAngle() : party.get(0).getDeltaMovement()).get(axis);
            if (Math.abs(heading) < 0.01) heading = from.center().get(axis) - party.get(0).position().get(axis);
            return heading < 0 ? -1 : 1;
        }

        private static Direction.AxisDirection direction(int side) {
            return side < 0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE;
        }

        private static AABB box(Vec3 pos, float width, float height) {
            return new AABB(pos.x - width / 2, pos.y, pos.z - width / 2, pos.x + width / 2, pos.y + height, pos.z + width / 2);
        }

        private static boolean fits(ServerLevel level, Vec3 pos, float width, float height) {
            AABB box = box(pos, width, height).deflate(0.001);
            return level.noCollision(box) && !level.containsAnyLiquid(box);
        }

        private static boolean hasFloor(ServerLevel level, Vec3 pos, float width) {
            return !level.noCollision(box(pos.subtract(0, MAX_DROP, 0), width, MAX_DROP));
        }

        private float yaw(float yaw) {
            return Mth.wrapDegrees(facing != null ? facing : yaw + turn);
        }

        private Vec3 speed(Vec3 speed) {
            return facing != null ? Vec3.ZERO : speed.yRot(-turn * Mth.DEG_TO_RAD);
        }
    }
}
