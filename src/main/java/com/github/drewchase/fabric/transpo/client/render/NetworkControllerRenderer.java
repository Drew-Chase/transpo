package com.github.drewchase.fabric.transpo.client.render;

import net.minecraft.client.Minecraft;
import com.github.drewchase.fabric.transpo.block.entity.NetworkControllerBlockEntity;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
//? if >=1.19.4 {
import net.minecraft.world.item.ItemDisplayContext;
//?} else
/*import net.minecraft.client.renderer.block.model.ItemTransforms;*/
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Draws the item passing through the controller as a slowly spinning, bobbing item in the open core.
 */
@ClientOnly
public class NetworkControllerRenderer implements BlockEntityRenderer<NetworkControllerBlockEntity> {
    private static final float SPIN_DEGREES_PER_TICK = 3.0F;
    private static final float BOB_AMPLITUDE = 0.04F;
    private static final float SCALE = 1.0F;

    private final ItemRenderer itemRenderer;

    public NetworkControllerRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
    }

    @Override
    public void render(NetworkControllerBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight, int packedOverlay/*? if >=1.21.5 {*//*, net.minecraft.world.phys.Vec3 camera*//*?}*/) {
        ItemStack stack = blockEntity.getDisplayedItem();
        Level level = blockEntity.getLevel();
        if (stack.isEmpty() || level == null) {
            return;
        }

        // Offset by position so neighbouring controllers don't spin in lockstep.
        long seed = blockEntity.getBlockPos().asLong();
        float time = (level.getGameTime() % 24000L) + partialTick + (seed & 0xFF);

        poseStack.pushPose();
        // The GROUND transform lifts flat items 2px and halves them, so this centres the item at y = 8px.
        poseStack.translate(0.5F, 0.375F + Mth.sin(time * 0.1F) * BOB_AMPLITUDE, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * SPIN_DEGREES_PER_TICK));
        poseStack.scale(SCALE, SCALE, SCALE);
        // Full bright: the core is lit by the network, not the world.
        //? if >=1.19.4 {
        itemRenderer.renderStatic(stack, ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, poseStack, buffers, level, (int) seed);
        //?} else
        /*itemRenderer.renderStatic(stack, ItemTransforms.TransformType.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, poseStack, buffers, (int) seed);*/
        poseStack.popPose();
    }
}
