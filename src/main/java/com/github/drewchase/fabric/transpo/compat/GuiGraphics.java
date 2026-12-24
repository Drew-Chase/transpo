package com.github.drewchase.fabric.transpo.compat;
//? if <1.20 {

/*import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/^* Draws on screens with the methods Minecraft has since 1.20, as far as we use them. *^/
public final class GuiGraphics {
    /^* Reaches what Minecraft keeps for its own screens. *^/
    private static final class Parts extends GuiComponent {
        private void gradient(PoseStack pose, int left, int top, int right, int bottom, int from, int to) {
            fillGradient(pose, left, top, right, bottom, from, to);
        }
    }

    private static final Parts PARTS = new Parts();
    /^* The areas that limit drawing: left, top, right, bottom. They span one frame, but a new one begins whenever a screen draws. *^/
    private static final java.util.ArrayDeque<int[]> SCISSORS = new java.util.ArrayDeque<>();

    private final Minecraft client = Minecraft.getInstance();
    private final PoseStack pose;

    public GuiGraphics(PoseStack pose) {
        this.pose = pose;
    }

    public PoseStack pose() {
        return pose;
    }

    public int guiWidth() {
        return client.getWindow().getGuiScaledWidth();
    }

    public int guiHeight() {
        return client.getWindow().getGuiScaledHeight();
    }

    public void fill(int left, int top, int right, int bottom, int color) {
        GuiComponent.fill(pose, left, top, right, bottom, color);
    }

    public void fillGradient(int left, int top, int right, int bottom, int from, int to) {
        PARTS.gradient(pose, left, top, right, bottom, from, to);
    }

    public void drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, color);
        else font.draw(pose, text, x, y, color);
    }

    public void drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, color);
        else font.draw(pose, text, x, y, color);
    }

    public void blit(ResourceLocation texture, int x, int y, int drawnWidth, int drawnHeight, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        GuiComponent.blit(pose, x, y, drawnWidth, drawnHeight, u, v, width, height, textureWidth, textureHeight);
    }

    public void blit(int x, int y, int z, int width, int height, TextureAtlasSprite sprite, float red, float green, float blue, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        //? if >=1.19.3 {
        /^RenderSystem.setShaderTexture(0, sprite.atlasLocation());
        ^///?} else
        RenderSystem.setShaderTexture(0, sprite.atlas().location());
        setColor(red, green, blue, alpha);
        GuiComponent.blit(pose, x, y, z, width, height, sprite);
        setColor(1, 1, 1, 1);
    }

    public void setColor(float red, float green, float blue, float alpha) {
        RenderSystem.setShaderColor(red, green, blue, alpha);
    }

    public void renderFakeItem(ItemStack stack, int x, int y) {
        //? if >=1.19.4 {
        /^client.getItemRenderer().renderAndDecorateFakeItem(pose, stack, x, y);
        ^///?} else {
        // These items know nothing of the pose, only of the view everything is drawn in.
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.mulPoseMatrix(pose.last().pose());
        RenderSystem.applyModelViewMatrix();
        client.getItemRenderer().renderAndDecorateFakeItem(stack, x, y);
        view.popPose();
        RenderSystem.applyModelViewMatrix();
        //?}
    }

    public void renderComponentTooltip(Font font, java.util.List<Component> lines, int mouseX, int mouseY) {
        if (client.screen != null) client.screen.renderComponentTooltip(pose, lines, mouseX, mouseY);
    }

    /^* Limits drawing to an area, inside the area that is already set. *^/
    public void enableScissor(int left, int top, int right, int bottom) {
        int[] outer = SCISSORS.peek();
        if (outer != null) {
            left = Math.max(left, outer[0]);
            top = Math.max(top, outer[1]);
            right = Math.min(right, outer[2]);
            bottom = Math.min(bottom, outer[3]);
        }
        SCISSORS.push(new int[]{left, top, Math.max(left, right), Math.max(top, bottom)});
        scissor();
    }

    public void disableScissor() {
        SCISSORS.pop();
        scissor();
    }

    private void scissor() {
        int[] area = SCISSORS.peek();
        if (area == null) {
            RenderSystem.disableScissor();
            return;
        }
        Window window = client.getWindow();
        double scale = window.getGuiScale();
        RenderSystem.enableScissor((int) (area[0] * scale), (int) (window.getHeight() - area[3] * scale), (int) ((area[2] - area[0]) * scale), (int) ((area[3] - area[1]) * scale));
    }
}
*///?}
