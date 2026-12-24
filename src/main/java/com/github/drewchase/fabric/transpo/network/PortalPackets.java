package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.network.NodePackets.NodeEntry;
import com.github.drewchase.fabric.transpo.portal.Allowed;
import com.github.drewchase.fabric.transpo.portal.PortalPower.NetworkState;
import com.github.drewchase.fabric.transpo.portal.Routing;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class PortalPackets {
    private PortalPackets() {
    }

    /** Everything about the open portal except its destinations. The blocked types are registry IDs. */
    public record PortalState(String name, DyeColor color, boolean colorChosen, Routing routing, int delay, int cooldown, Allowed allowed, List<Integer> blocked, PortalAccess access, PowerState power, int cost, Optional<LastTrip> lastTrip, long today) {
    }

    /** The members are empty for players who may not change them. */
    public record PortalAccess(String owner, boolean isPublic, boolean canEdit, List<NetworkMember> members) {
    }

    /** The name is empty when this player may not use the network. */
    public record PowerState(long stored, long capacity, boolean module, NetworkState network, String networkName) {
    }

    public record LastTrip(String traveler, long time, boolean arrival) {
    }

    public record Destinations(List<Destination> destinations) {
    }

    /** The cost is what a trip from the open portal takes, or -1 without an exit. Its position is only for those who may know it. */
    public record Destination(UUID network, Optional<BlockPos> exit, int cost) {
    }

    /** The other portals of the destination. */
    public record PortalPeers(List<PortalPeer> peers) {
    }

    /** The cost is what a trip from the open portal takes. */
    public record PortalPeer(NodeEntry node, DyeColor color, int cost, boolean open, boolean picked) {
    }

    /** The player started to wait in a portal for this many ticks, or stopped with zero. */
    public record PortalWait(int ticks) {
    }

    /** A portal takes the player to the other end now. */
    public record PortalTrip() {
    }

    public record PortalMemberResult(String name, MemberResult result) {
    }

    /** Empty for one no other portal of the destination has. */
    public record SetPortalColor(Optional<DyeColor> color) {
    }

    /** An empty name takes the name away. */
    public record RenamePortal(String name) {
    }

    public record SetRouting(Routing routing) {
    }

    /** One of the {@link PortalPeers}, by its node ID. */
    public record PickPortal(int node) {
    }

    /** In seconds. */
    public record SetPortalTimes(int delay, int cooldown) {
    }

    public record SetAllowed(Allowed allowed) {
    }

    public record AllowType(ResourceLocation type, boolean allowed) {
    }

    public record AllowAllTypes(boolean allowed) {
    }

    public record SetPortalPublic(boolean isPublic) {
    }

    public record AddPortalMember(String name) {
    }

    public record RemovePortalMember(UUID player) {
    }
}
