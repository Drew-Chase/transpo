package com.github.drewchase.fabric.transpo.portal;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.persistence.PortalIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.transfer.ControllerLink;
import com.github.drewchase.fabric.transpo.transfer.ControllerMode;
import net.fabricmc.fabric.api.dimension.v1.FabricDimensions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Moves what touches a portal to the other end. It runs after the tick, when nothing is in the middle of moving. */
public final class PortalTravel {
    public static final TagKey<EntityType<?>> BLOCKED = TagKey.create(Registries.ENTITY_TYPE, Transpo.id("portal_blocked"));

    /** Loads the other end and lets whatever arrives walk away from it. */
    private static final TicketType<BlockPos> TICKET = TicketType.create("transpo_portal", Vec3i::compareTo, 100);
    private static final int TICKET_RADIUS = 3;
    /** Items on the ground check their surroundings only every fourth tick. */
    private static final int FORGET_TICKS = 10;
    private static final int RETRY_TICKS = 20;
    /** Something this young was inside when it loaded, so it did not walk in. */
    private static final int LOADED_AGE = 1;
    private static final int LOADED_PLAYER_AGE = 5;
    private static final int MAX_DROP = 3;

    private final MinecraftServer server;
    private final Map<UUID, Visit> visits = new HashMap<>();
    private final Map<UUID, Step> steps = new LinkedHashMap<>();

    PortalTravel(MinecraftServer server) {
        this.server = server;
    }

    /** Called for each surface block an entity touches, every tick. */
    public void enter(Portal portal, Entity entity) {
        Entity root = entity.getRootVehicle();
        if (root.isRemoved() || entity.isSpectator()) return;
        int now = server.getTickCount();
        Visit visit = visits.get(root.getUUID());
        if (visit != null) {
            visit.seen = now;
            if (visit.arrived || now < visit.retry) return;
        } else if (root.tickCount <= (root instanceof Player ? LOADED_PLAYER_AGE : LOADED_AGE)) {
            visits.put(root.getUUID(), new Visit(portal, true, now, 0));
            return;
        }
        steps.putIfAbsent(root.getUUID(), new Step(portal, root));
    }

    void tick() {
        int now = server.getTickCount();
        if (!steps.isEmpty()) {
            List<Step> current = List.copyOf(steps.values());
            steps.clear();
            for (Step step : current) {
                if (step.root.isRemoved()) continue;
                Result result = travel(step.portal, step.root);
                if (result == Result.DONE) continue;
                visits.put(step.root.getUUID(), new Visit(step.portal, false, now, now + (result == Result.LOADING ? 1 : RETRY_TICKS)));
                if (result != Result.LOADING) tell(step.root, result);
            }
        }
        if (!visits.isEmpty()) visits.entrySet().removeIf(entry -> now - entry.getValue().seen > FORGET_TICKS && !isInside(entry.getKey(), entry.getValue()));
    }

    /** Whether an arrival that stopped ticking is still in the portal, and must leave it before it can travel. */
    private boolean isInside(UUID id, Visit visit) {
        ServerLevel level = PortalSystem.get(server).level(visit.portal);
        Entity entity = level == null || !visit.arrived || visit.portal.shape() == null ? null : level.getEntity(id);
        return entity != null && entity.getBoundingBox().intersects(visit.portal.shape().bounds());
    }

    private static void tell(Entity root, Result result) {
        root.getSelfAndPassengers().filter(ServerPlayer.class::isInstance).forEach(player -> ((ServerPlayer) player).displayClientMessage(Component.translatable("message.transpo.portal." + result.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.RED), true));
    }

    private Result travel(Portal from, Entity root) {
        PortalSystem system = PortalSystem.get(server);
        ServerLevel level = system.level(from);
        if (from.shape() == null || level == null || root.level() != level) return Result.CLOSED;
        List<Entity> party = root.getSelfAndPassengers().toList();
        for (Entity member : party) {
            // The game says no for everything mounted. They get off before they are moved, so it does not count here.
            boolean mounted = member.isPassenger() || member.isVehicle();
            if (!mounted && !member.canChangeDimensions() || member.getType().is(BLOCKED) || !from.admits(member)) return Result.NOT_ALLOWED;
        }
        ControllerLink link = system.link(from);
        if (link == null) return Result.NOT_LINKED;
        boolean entering = link.mode() == ControllerMode.INPUT;
        Portal to = entering ? system.exit(link.network()) : wayBack(system, from, party, link.network());
        if (to == null) return entering ? Result.NO_EXIT : Result.NO_RETURN;
        ServerLevel destination = system.level(to);
        if (to.shape() == null || destination == null) return Result.CLOSED;
        int cost = PortalSystem.cost(from, to);
        PortalPower power = PortalPower.of(level, from.shape());
        if (power.stored() < cost) return Result.NO_ENERGY;
        BlockPos center = BlockPos.containing(to.shape().center());
        destination.getChunkSource().addRegionTicket(TICKET, new ChunkPos(center), TICKET_RADIUS, center);
        if (!PortalFinder.loaded(destination, to.shape())) return Result.LOADING;
        if (!power.spend(server, cost)) return Result.NO_ENERGY;
        if (entering) for (Entity member : party) PortalIndex.get(server).remember(member, to.controller(), from.controller());
        record(link.network(), from, to, party);
        move(party, from.shape(), level, to, destination);
        return Result.DONE;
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
        history.record(network, 1);
        history.record(network, PortalSystem.port(from), 1);
        history.record(network, PortalSystem.port(to), 1);
    }

    private void move(List<Entity> party, PortalShape from, ServerLevel level, Portal to, ServerLevel destination) {
        Entity root = party.get(0);
        Arrival arrival = Arrival.find(from, to.shape(), destination, party);
        Map<Entity, Entity> vehicles = new HashMap<>();
        for (Entity member : party) if (member.getVehicle() != null) vehicles.put(member, member.getVehicle());
        for (int i = party.size() - 1; i > 0; i--) party.get(i).stopRiding();
        level.playSound(null, root.getX(), root.getY(), root.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.5F, 1.2F);
        Map<Entity, Entity> moved = new HashMap<>();
        int now = server.getTickCount();
        for (Entity member : party) {
            visits.put(member.getUUID(), new Visit(to, true, now, 0));
            float yaw = arrival.yaw(member.getYRot());
            Entity arrived = FabricDimensions.teleport(member, destination, new PortalInfo(arrival.pos, arrival.speed(member.getDeltaMovement()), yaw, member.getXRot()));
            if (arrived == null) continue;
            arrived.fallDistance = 0;
            moved.put(member, arrived);
        }
        // The party is listed from the bottom up, so each vehicle is seated before what rides on it.
        for (Entity member : party) {
            Entity vehicle = moved.get(vehicles.get(member));
            if (vehicle != null && moved.containsKey(member)) moved.get(member).startRiding(vehicle, true);
        }
        destination.playSound(null, arrival.pos.x, arrival.pos.y, arrival.pos.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.5F, 1);
    }

    private enum Result {
        DONE, LOADING, NOT_ALLOWED, NOT_LINKED, NO_EXIT, NO_RETURN, CLOSED, NO_ENERGY
    }

    private record Step(Portal portal, Entity root) {
    }

    private static final class Visit {
        private final Portal portal;
        private final boolean arrived;
        private final int retry;
        private int seen;

        private Visit(Portal portal, boolean arrived, int seen, int retry) {
            this.portal = portal;
            this.arrived = arrived;
            this.seen = seen;
            this.retry = retry;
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
                Vec3 front = inside.relative(Direction.fromAxisAndDirection(to.axis(), direction(candidate)), 0.55 + width / 2);
                if (!fits(level, front, width, height) || !hasFloor(level, front, width)) continue;
                chosen = candidate;
                pos = front;
                break;
            }
            float facing = Direction.fromAxisAndDirection(to.axis(), direction(chosen)).toYRot();
            if (from.axis() == Direction.Axis.Y) return new Arrival(pos, 0, facing);
            return new Arrival(pos, facing - Direction.fromAxisAndDirection(from.axis(), direction(side)).toYRot(), null);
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
