package com.github.drewchase.fabric.transpo.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ControllerPackets {
    private ControllerPackets() {
    }

    public record NetworkEntry(UUID id, String name, int icon, DyeColor color, boolean isPublic, String owner, boolean canEdit, String dimension, int worlds, int inputs, int outputs) {
    }

    public record NetworkList(List<NetworkEntry> networks, Optional<UUID> linked, boolean restricted) {
    }

    /** Capacity is zero for a network without batteries. */
    public record NetworkRate(UUID id, float rate, long stored, long capacity) {
    }

    public record NetworkRates(List<NetworkRate> rates, int secondsSinceTransfer) {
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

    public record RequestList() {
    }

    public record CreateNetwork(String name, ResourceLocation icon, int color, boolean isPublic) {
    }

    public record UpdateNetwork(UUID id, String name, ResourceLocation icon, int color, boolean isPublic) {
    }

    public record DeleteNetwork(UUID id) {
    }

    public record LinkNetwork(UUID id) {
    }

    public record UnlinkNetwork() {
    }

    public record RequestMembers(UUID network) {
    }

    public record AddMember(UUID network, String name) {
    }

    public record RemoveMember(UUID network, UUID player) {
    }
}
