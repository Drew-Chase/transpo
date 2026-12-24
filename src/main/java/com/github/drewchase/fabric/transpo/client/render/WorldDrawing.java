package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.platform.WorldRenderListener;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** What is drawn into the finished world where the loader has no event for that, called by {@code LevelMixin}. */
@ClientOnly
public final class WorldDrawing {
    private static final List<WorldRenderListener> LISTENERS = new ArrayList<>();

    private WorldDrawing() {
    }

    public static void add(WorldRenderListener listener) {
        LISTENERS.add(listener);
    }

    public static void draw() {
        //? if >=1.21.2 {
        /*Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.getMainCamera();
        Matrix4f pose = new Matrix4f().rotation(camera.rotation().conjugate(new org.joml.Quaternionf()));
        for (WorldRenderListener listener : LISTENERS) listener.render(pose, camera./^? if >=1.21.11 {^//^position^//^?} else {^/getPosition/^?}^/(), client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        *///?}
    }
}
