package com.github.drewchase.fabric.transpo.platform;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

@ClientOnly
@FunctionalInterface
public interface WorldRenderListener {
    /** Draws with positions relative to the camera. */
    void render(Matrix4f pose, Vec3 camera, float partialTick);
}
