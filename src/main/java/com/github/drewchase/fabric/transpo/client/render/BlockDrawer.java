package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.19.4 {
import net.minecraft.world.item.ItemDisplayContext;
//?} else
/*import net.minecraft.client.renderer.block.model.ItemTransforms;*/
//? if >=1.21.9 {
/*import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
*///?} else
import net.minecraft.client.renderer.MultiBufferSource;

/** Draws a block entity. Since 1.21.9 Minecraft collects shapes first and draws them later, sorted by their type. */
@ClientOnly
public abstract class BlockDrawer<T extends BlockEntity> implements BlockEntityRenderer<T/*? if >=1.21.9 {*//*, BlockDrawer.State<T>*//*?}*/> {
    protected abstract void draw(T blockEntity, float partialTick, PoseStack pose, Shapes shapes, int light, int overlay);

    /** Where a block entity puts what it draws. */
    protected interface Shapes {
        void add(PoseStack pose, RenderType type, Shape shape);

        /** An item as it looks on the ground. */
        void item(PoseStack pose, ItemStack stack, Level level, int light, int seed);
    }

    @FunctionalInterface
    protected interface Shape {
        void draw(PoseStack.Pose pose, VertexConsumer consumer);
    }
    //? if >=1.21.9 {

    /*public static final class State<T extends BlockEntity> extends BlockEntityRenderState {
        private @Nullable T blockEntity;
        private float partialTick;
    }

    @Override
    public State<T> createRenderState() {
        return new State<>();
    }

    @Override
    public void extractRenderState(T blockEntity, State<T> state, float partialTick, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, camera, breaking);
        state.blockEntity = blockEntity;
        state.partialTick = partialTick;
    }

    @Override
    public void submit(State<T> state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.blockEntity != null) draw(state.blockEntity, state.partialTick, pose, new Collected(collector), state.lightCoords, OverlayTexture.NO_OVERLAY);
    }

    private record Collected(SubmitNodeCollector collector) implements Shapes {
        @Override
        public void add(PoseStack pose, RenderType type, Shape shape) {
            collector.submitCustomGeometry(pose, type, shape::draw);
        }

        @Override
        public void item(PoseStack pose, ItemStack stack, Level level, int light, int seed) {
            ItemStackRenderState item = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GROUND, level, null, seed);
            item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        }
    }
    *///?} else {

    @Override
    public void render(T blockEntity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay/*? if >=1.21.5 {*//*, net.minecraft.world.phys.Vec3 camera*//*?}*/) {
        draw(blockEntity, partialTick, pose, new Direct(buffers), light, overlay);
    }

    private record Direct(MultiBufferSource buffers) implements Shapes {
        @Override
        public void add(PoseStack pose, RenderType type, Shape shape) {
            shape.draw(pose.last(), buffers.getBuffer(type));
        }

        @Override
        public void item(PoseStack pose, ItemStack stack, Level level, int light, int seed) {
            //? if >=1.19.4 {
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, level, seed);
            //?} else
            /*Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemTransforms.TransformType.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, seed);*/
        }
    }
    //?}
}
