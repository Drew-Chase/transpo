package com.github.drewchase.fabric.transpo.compat;
//? if >=1.21 {

/*import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/^* Moving to another dimension needs no help of the loader since 1.21. *^/
public final class Teleports {
    private Teleports() {
    }

    public static @Nullable Entity move(Entity entity, ServerLevel level, Vec3 pos, Vec3 speed, float yaw, float pitch) {
        Entity moved = entity.changeDimension(new DimensionTransition(level, pos, speed, yaw, pitch, DimensionTransition.DO_NOTHING));
        if (moved != null) moved.setYHeadRot(yaw);
        return moved;
    }
}
*///?}
