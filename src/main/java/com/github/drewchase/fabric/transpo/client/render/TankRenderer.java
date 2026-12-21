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
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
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
        BlockState state = tank.getBlockState();
        if (fluid.isBlank() || tank.amount() <= 0 || !(state.getBlock() instanceof TankBlock block)) return;
        TextureAtlasSprite sprite = FluidVariantRendering.getSprite(fluid);
        if (sprite == null) return;
        int color = FluidVariantRendering.getColor(fluid, tank.getLevel(), tank.getBlockPos());
        float fill = fill(tank, block);
        // Joined sides reach the block edge, so a joined tank reads as one body of fluid.
        float x0 = joined(state, Direction.WEST) ? 0 : MIN, x1 = joined(state, Direction.EAST) ? 1 : MAX;
        float z0 = joined(state, Direction.NORTH) ? 0 : MIN, z1 = joined(state, Direction.SOUTH) ? 1 : MAX;
        float lo = joined(state, Direction.DOWN) ? 0 : MIN, hi = joined(state, Direction.UP) ? 1 : MAX;
        float height = (hi - lo) * fill;
        boolean gas = FluidVariantAttributes.isLighterThanAir(fluid);
        float bottom = gas ? hi - height : lo;
        float top = gas ? hi : lo + height;
        int brightness = FluidVariantAttributes.getLuminance(fluid) > 0 ? LightTexture.FULL_BRIGHT : light;
        VertexConsumer consumer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        Quad quad = new Quad(consumer, pose.last().pose(), pose.last().normal(), sprite, color, brightness, overlay, x0, x1, z0, z1);
        if (!(fill >= 1 && covered(tank, fluid, Direction.UP, 0))) quad.top(top);
        if (gas && !(fill >= 1 && covered(tank, fluid, Direction.DOWN, 0))) quad.bottom(bottom);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!covered(tank, fluid, side, fill)) quad.side(side, bottom, top);
        }
    }

    private static boolean joined(BlockState state, Direction side) {
        return state.getValue(TankBlock.side(side));
    }

    private static float fill(TankBlockEntity tank, TankBlock block) {
        return Mth.clamp((float) tank.amount() / block.capacity(), LOWEST, 1F);
    }

    /** A joined neighbour holding the same fluid at least as high hides this face. */
    private static boolean covered(TankBlockEntity tank, FluidVariant fluid, Direction side, float fill) {
        if (!joined(tank.getBlockState(), side) || tank.getLevel() == null) return false;
        if (!(tank.getLevel().getBlockEntity(tank.getBlockPos().relative(side)) instanceof TankBlockEntity other) || !other.fluid().equals(fluid) || other.amount() <= 0) return false;
        return !(other.getBlockState().getBlock() instanceof TankBlock block) || fill(other, block) >= fill;
    }

    private record Quad(VertexConsumer consumer, Matrix4f matrix, Matrix3f normal, TextureAtlasSprite sprite, int color, int light, int overlay,
                        float x0, float x1, float z0, float z1) {
        void top(float y) {
            vertex(x0, y, z0, x0, z0, 0, 1, 0);
            vertex(x0, y, z1, x0, z1, 0, 1, 0);
            vertex(x1, y, z1, x1, z1, 0, 1, 0);
            vertex(x1, y, z0, x1, z0, 0, 1, 0);
        }

        void bottom(float y) {
            vertex(x0, y, z0, x0, z0, 0, -1, 0);
            vertex(x1, y, z0, x1, z0, 0, -1, 0);
            vertex(x1, y, z1, x1, z1, 0, -1, 0);
            vertex(x0, y, z1, x0, z1, 0, -1, 0);
        }

        void side(Direction side, float bottom, float top) {
            switch (side) {
                case NORTH -> {
                    vertex(x0, bottom, z0, x0, 1 - bottom, 0, 0, -1);
                    vertex(x0, top, z0, x0, 1 - top, 0, 0, -1);
                    vertex(x1, top, z0, x1, 1 - top, 0, 0, -1);
                    vertex(x1, bottom, z0, x1, 1 - bottom, 0, 0, -1);
                }
                case SOUTH -> {
                    vertex(x1, bottom, z1, x1, 1 - bottom, 0, 0, 1);
                    vertex(x1, top, z1, x1, 1 - top, 0, 0, 1);
                    vertex(x0, top, z1, x0, 1 - top, 0, 0, 1);
                    vertex(x0, bottom, z1, x0, 1 - bottom, 0, 0, 1);
                }
                case WEST -> {
                    vertex(x0, bottom, z1, z1, 1 - bottom, -1, 0, 0);
                    vertex(x0, top, z1, z1, 1 - top, -1, 0, 0);
                    vertex(x0, top, z0, z0, 1 - top, -1, 0, 0);
                    vertex(x0, bottom, z0, z0, 1 - bottom, -1, 0, 0);
                }
                case EAST -> {
                    vertex(x1, bottom, z0, z0, 1 - bottom, 1, 0, 0);
                    vertex(x1, top, z0, z0, 1 - top, 1, 0, 0);
                    vertex(x1, top, z1, z1, 1 - top, 1, 0, 0);
                    vertex(x1, bottom, z1, z1, 1 - bottom, 1, 0, 0);
                }
                default -> {
                }
            }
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
