package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;

/** The parts of rendering that every few versions of Minecraft change. */
@ClientOnly
final class Vertices {
    private Vertices() {
    }

    static void color(VertexConsumer consumer, Matrix4f pose, float x, float y, float z, float red, float green, float blue, float alpha) {
        //? if >=1.21 {
        /*consumer.addVertex(pose, x, y, z).setColor(red, green, blue, alpha);
        *///?} else
        consumer.vertex(pose, x, y, z).color(red, green, blue, alpha).endVertex();
    }

    /** A vertex of a block, with an RGB color. */
    static void block(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        //? if >=1.21 {
        /*consumer.addVertex(pose, x, y, z).setColor(0xFF000000 | color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        *///?} else {
        consumer.vertex(pose.pose(), x, y, z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 0xFF).uv(u, v).overlayCoords(overlay).uv2(light)
                //? if >=1.20.5 {
                /*.normal(pose, nx, ny, nz).endVertex();
                *///?} else
                .normal(pose.normal(), nx, ny, nz).endVertex();
        //?}
    }

    /** The place on a sprite, from 0 to 1. */
    static float u(TextureAtlasSprite sprite, float part) {
        return sprite.getU(part/*? if <1.20.2 {*/ * 16/*?}*/);
    }

    static float v(TextureAtlasSprite sprite, float part) {
        return sprite.getV(part/*? if <1.20.2 {*/ * 16/*?}*/);
    }

    /** Ticks since the last frame. */
    static float frameTime(Minecraft client) {
        //? if >=1.21 {
        /*return client.getTimer().getGameTimeDeltaTicks();
        *///?} else
        return client.getDeltaFrameTime();
    }
}
