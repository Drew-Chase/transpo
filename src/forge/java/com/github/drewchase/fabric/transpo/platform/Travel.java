package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

//? if >=1.21 {
/*import com.github.drewchase.fabric.transpo.compat.Teleports;
*///?} else {
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraftforge.common.util.ITeleporter;

import java.util.function.Function;
//?}

/** Puts entities somewhere else, also in another dimension. */
public final class Travel {
    private Travel() {
    }

    /** Returns the entity at its new place, which is another object if it changed the dimension, or null if it did not move. */
    public static @Nullable Entity teleport(Entity entity, ServerLevel level, Vec3 pos, Vec3 speed, float yaw, float pitch) {
        //? if >=1.21 {
        /*return Teleports.move(entity, level, pos, speed, yaw, pitch);
        *///?} else {
        if (entity.level() != level) return entity.changeDimension(level, new Arrival(new PortalInfo(pos, speed, yaw, pitch)));
        if (entity instanceof ServerPlayer player) player.connection.teleport(pos.x, pos.y, pos.z, yaw, pitch);
        else entity.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
        entity.setDeltaMovement(speed);
        entity.setYHeadRot(yaw);
        return entity;
        //?}
    }

    //? if <1.21 {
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
    //?}
}
