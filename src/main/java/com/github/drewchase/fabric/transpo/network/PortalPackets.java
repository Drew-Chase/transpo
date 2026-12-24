package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import com.github.drewchase.fabric.transpo.portal.Allowed;
import com.github.drewchase.fabric.transpo.portal.PortalPower.NetworkState;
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
    public record PortalState(Optional<DyeColor> color, Allowed allowed, List<Integer> blocked, PortalAccess access, PowerState power, int cost, Optional<LastTrip> lastTrip, long today) {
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

    public record PortalMemberResult(String name, MemberResult result) {
    }

    /** Empty to follow the destination. */
    public record SetPortalColor(Optional<DyeColor> color) {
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
