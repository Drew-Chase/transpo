package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.MemberResult;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkMember;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.UUID;

public final class BusPackets {
    private BusPackets() {
    }

    public record HeldItem(int item, long amount) {
    }

    public record BusAccess(String network, String owner, boolean isPublic, boolean canEdit, List<NetworkMember> members) {
    }

    public record BusState(BusAccess access, boolean hasFilter, boolean allow, List<Integer> filtered, long moving, List<HeldItem> waiting) {
    }

    public record BusMemberResult(String name, MemberResult result) {
    }

    public record RequestBusState() {
    }

    public record SetBusPublic(boolean isPublic) {
    }

    public record AddBusMember(String name) {
    }

    public record RemoveBusMember(UUID player) {
    }

    public record RemoveBusFilter() {
    }

    public record PreviewConversion(BlockPos pos) {
    }

    public record ConversionPreview(BlockPos pos, int tier, int line, boolean allowed) {
    }

    /** What a pump holds, for the player looking at its screen. */
    public record PumpState(BlockPos pos, int fluid, long amount, long energy, int status) {
    }

    public record ConvertBus(BlockPos pos, boolean wholeLine) {
    }
}
