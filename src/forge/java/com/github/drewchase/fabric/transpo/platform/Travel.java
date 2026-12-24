package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Puts entities somewhere else, also in another dimension. */
public final class Travel {
    private Travel() {
    }

    /** Returns the entity at its new place, which is another object if it changed the dimension, or null if it did not move. */
    public static @Nullable Entity teleport(Entity entity, ServerLevel level, Vec3 pos, Vec3 speed, float yaw, float pitch) {
        if (entity.level() != level) return entity.changeDimension(level, new Arrival(new PortalInfo(pos, speed, yaw, pitch)));
        if (entity instanceof ServerPlayer player) player.connection.teleport(pos.x, pos.y, pos.z, yaw, pitch);
        else entity.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
        entity.setDeltaMovement(speed);
        entity.setYHeadRot(yaw);
        return entity;
    }

    private record Arrival(PortalInfo place) implements ITeleporter {
        @Override
        public PortalInfo getPortalInfo(Entity entity, ServerLevel level, Function<ServerLevel, PortalInfo> vanilla) {
            return place;
        }

        @Override
        public boolean playTeleportSound(ServerPlayer player, ServerLevel from, ServerLevel to) {
            return false;
        }
    }
}
