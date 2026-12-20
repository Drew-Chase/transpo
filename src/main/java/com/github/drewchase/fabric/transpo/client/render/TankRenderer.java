package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.block.TankBlock;
import com.github.drewchase.fabric.transpo.block.entity.TankBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public class TankRenderer implements BlockEntityRenderer<TankBlockEntity> {
    private static final float MIN = 0.0625F;
    private static final float MAX = 0.9375F;
    private static final float LOWEST = 0.04F;

    public TankRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TankBlockEntity tank, float delta, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        FluidVariant fluid = tank.fluid();
        if (fluid.isBlank() || tank.amount() <= 0 || !(tank.getBlockState().getBlock() instanceof TankBlock block)) return;
        TextureAtlasSprite sprite = FluidVariantRendering.getSprite(fluid);
        if (sprite == null) return;
        int color = FluidVariantRendering.getColor(fluid, tank.getLevel(), tank.getBlockPos());
        float fill = Mth.clamp((float) tank.amount() / block.capacity(), LOWEST, 1F);
        float height = (MAX - MIN) * fill;
        boolean gas = FluidVariantAttributes.isLighterThanAir(fluid);
        float bottom = gas ? MAX - height : MIN;
        float top = gas ? MAX : MIN + height;
        int brightness = FluidVariantAttributes.getLuminance(fluid) > 0 ? LightTexture.FULL_BRIGHT : light;
        VertexConsumer consumer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        Quad quad = new Quad(consumer, matrix, normal, sprite, color, brightness, overlay);
        quad.top(top);
        if (gas) quad.bottom(bottom);
        quad.side(bottom, top);
    }

    private record Quad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal, TextureAtlasSprite sprite, int color, int light, int overlay) {
        void top(float y) {
            vertex(MIN, y, MIN, MIN, MIN, 0, 1, 0);
            vertex(MIN, y, MAX, MIN, MAX, 0, 1, 0);
            vertex(MAX, y, MAX, MAX, MAX, 0, 1, 0);
            vertex(MAX, y, MIN, MAX, MIN, 0, 1, 0);
        }

        void bottom(float y) {
            vertex(MIN, y, MIN, MIN, MIN, 0, -1, 0);
            vertex(MAX, y, MIN, MAX, MIN, 0, -1, 0);
            vertex(MAX, y, MAX, MAX, MAX, 0, -1, 0);
            vertex(MIN, y, MAX, MIN, MAX, 0, -1, 0);
        }

        void side(float bottom, float top) {
            vertex(MIN, bottom, MIN, MIN, 1 - bottom, 0, 0, -1);
            vertex(MIN, top, MIN, MIN, 1 - top, 0, 0, -1);
            vertex(MAX, top, MIN, MAX, 1 - top, 0, 0, -1);
            vertex(MAX, bottom, MIN, MAX, 1 - bottom, 0, 0, -1);
            vertex(MAX, bottom, MAX, MAX, 1 - bottom, 0, 0, 1);
            vertex(MAX, top, MAX, MAX, 1 - top, 0, 0, 1);
            vertex(MIN, top, MAX, MIN, 1 - top, 0, 0, 1);
            vertex(MIN, bottom, MAX, MIN, 1 - bottom, 0, 0, 1);
            vertex(MIN, bottom, MAX, MAX, 1 - bottom, -1, 0, 0);
            vertex(MIN, top, MAX, MAX, 1 - top, -1, 0, 0);
            vertex(MIN, top, MIN, MIN, 1 - top, -1, 0, 0);
            vertex(MIN, bottom, MIN, MIN, 1 - bottom, -1, 0, 0);
            vertex(MAX, bottom, MIN, MIN, 1 - bottom, 1, 0, 0);
            vertex(MAX, top, MIN, MIN, 1 - top, 1, 0, 0);
            vertex(MAX, top, MAX, MAX, 1 - top, 1, 0, 0);
            vertex(MAX, bottom, MAX, MAX, 1 - bottom, 1, 0, 0);
        }

        private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            consumer.vertex(matrix, x, y, z)
                    .color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 0xFF)
                    .uv(sprite.getU(u * 16), sprite.getV(v * 16))
                    .overlayCoords(overlay)
                    .uv2(light)
                    .normal(normal, nx, ny, nz)
                    .endVertex();
        }
    }
}
