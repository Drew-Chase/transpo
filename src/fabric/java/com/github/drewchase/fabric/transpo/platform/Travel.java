package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
//? if >=1.21 {
/*import com.github.drewchase.fabric.transpo.compat.Teleports;
*///?} else {
import net.fabricmc.fabric.api.dimension.v1.FabricDimensions;
import net.minecraft.world.level.portal.PortalInfo;
//?}

/** Puts entities somewhere else, also in another dimension. */
public final class Travel {
    private Travel() {
    }

    /** Returns the entity at its new place, which is another object if it changed the dimension, or null if it did not move. */
    public static @Nullable Entity teleport(Entity entity, ServerLevel level, Vec3 pos, Vec3 speed, float yaw, float pitch) {
        //? if >=1.21 {
        /*return Teleports.move(entity, level, pos, speed, yaw, pitch);
        *///?} else
        return FabricDimensions.teleport(entity, level, new PortalInfo(pos, speed, yaw, pitch));
    }
}
