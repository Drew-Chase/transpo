package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ControllerPackets {
    private ControllerPackets() {
    }

    public record NetworkEntry(UUID id, TransferType type, String name, int icon, DyeColor color, boolean isPublic, String owner, boolean canEdit, String dimension, int worlds, int inputs, int outputs) {
    }

    /** One entry in {@code channels} for each type of the menu, in the same order. */
    public record NetworkList(List<NetworkEntry> networks, List<Channel> channels) {
    }

    /** A restricted channel is linked to a network this player may not use, which is why it has no id. */
    public record Channel(Optional<UUID> linked, boolean restricted) {
    }

    /** Capacity is zero for a network without batteries. */
    public record NetworkRate(UUID id, float rate, long stored, long capacity) {
    }

    /** The seconds are -1 for a channel that never moved anything. */
    public record NetworkRates(List<NetworkRate> rates, List<Integer> secondsSinceTransfer) {
    }

    public record NetworkCreated(UUID id) {
    }

    public record NetworkMember(UUID id, String name) {
    }

    public record NetworkMembers(UUID network, List<NetworkMember> members) {
    }

    public enum MemberResult {
        ADDED, NOT_FOUND, ALREADY_ADDED, OWNER, FULL, BUSY
    }

    public record MemberAdded(UUID network, String name, MemberResult result) {
    }

    /** The large battery whose screen is open: how many blocks it has and what is in it. */
    public record BatteryState(int count, long stored, long capacity) {
    }

    public record RequestList() {
    }

    public record CreateNetwork(TransferType type, String name, ResourceLocation icon, int color, boolean isPublic) {
    }

    public record UpdateNetwork(UUID id, String name, ResourceLocation icon, int color, boolean isPublic) {
    }

    public record DeleteNetwork(UUID id) {
    }

    public record LinkNetwork(UUID id) {
    }

    public record UnlinkNetwork(TransferType type) {
    }

    public record RequestMembers(UUID network) {
    }

    public record AddMember(UUID network, String name) {
    }

    public record RemoveMember(UUID network, UUID player) {
    }
}
