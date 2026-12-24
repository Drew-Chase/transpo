package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.InputEvent;
//? if >=1.19 && !(forge && >=1.20.5) {
import net.minecraftforge.client.event.RenderGuiEvent;
//?} elif <1.19
/*import net.minecraftforge.client.event.RenderGameOverlayEvent;*/
//? if !(forge && >=1.21.2)
import net.minecraftforge.client.event.RenderLevelStageEvent;
//? if neoforge && >=1.20.5 {
/*import net.neoforged.neoforge.client.event.ClientTickEvent;
*///?} else
import net.minecraftforge.event.TickEvent;

import java.util.function.Consumer;
import java.util.function.DoublePredicate;

/** The events of the loader that the mod listens to on a client. */
@ClientOnly
public final class ClientEvents {
    //? if forge && >=1.20.5
    /*public static final java.util.List<Consumer<Canvas>> HUD = new java.util.ArrayList<>();*/

    //? if forge && >=1.21.2
    /*private static final java.util.List<WorldRenderListener> WORLD = new java.util.ArrayList<>();*/

    private ClientEvents() {
    }

    //? if forge && >=1.21.2 {
    /*public static void drawInWorld() {
        Minecraft client = Minecraft.getInstance();
        net.minecraft.client.Camera camera = client.gameRenderer.getMainCamera();
        org.joml.Matrix4f pose = new org.joml.Matrix4f().rotation(camera.rotation().conjugate(new org.joml.Quaternionf()));
        for (WorldRenderListener listener : WORLD) listener.render(pose, camera.getPosition(), client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
    }
    *///?}

    /** At the end of the tick, also without a world. */
    public static void tick(Consumer<Minecraft> listener) {
        //? if neoforge && >=1.20.5 {
        /*Events.on(ClientTickEvent.Post.class, event -> listener.accept(Minecraft.getInstance()));
        *///?} elif forge && >=1.21.6 {
        /*Events.on(TickEvent.ClientTickEvent.Post.class, event -> listener.accept(Minecraft.getInstance()));
        *///?} else {
        Events.on(TickEvent.ClientTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.END) listener.accept(Minecraft.getInstance());
        });
        //?}
    }

    public static void hud(Consumer<Canvas> listener) {
        //? if forge && >=1.20.5 {
        /*HUD.add(listener);
        *///?} elif >=1.20 {
        Events.on(RenderGuiEvent.Post.class, event -> listener.accept(new Canvas(event.getGuiGraphics())));
        //?} elif >=1.19 {
        /*Events.on(RenderGuiEvent.Post.class, event -> listener.accept(new Canvas(new com.github.drewchase.fabric.transpo.compat.GuiGraphics(event.getPoseStack()))));
        *///?} else {
        /*Events.on(RenderGameOverlayEvent.Post.class, event -> {
            if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) listener.accept(new Canvas(new com.github.drewchase.fabric.transpo.compat.GuiGraphics(event.getMatrixStack())));
        });
        *///?}
    }

    /** After water and other translucent blocks. */
    public static void afterTranslucent(WorldRenderListener listener) {
        //? if forge && >=1.21.2 {
        /*WORLD.add(listener);
        *///?} elif neoforge && >=1.21.6 {
        /*Events.on(RenderLevelStageEvent.AfterTranslucentBlocks.class, event -> listener.render(event.getPoseStack().last().pose(), event.getCamera().getPosition(), event.getPartialTick().getGameTimeDeltaPartialTick(true)));
        *///?} else {
        Events.on(RenderLevelStageEvent.class, event -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) listener.render(event.getPoseStack()/*? if !(forge && >=1.20.5) {*/.last().pose()/*?}*/, event.getCamera().getPosition(), event.getPartialTick()/*? if neoforge && >=1.21 {*//*.getGameTimeDeltaPartialTick(true)*//*?}*/);
        });
        //?}
    }

    /** A click on a block. Anything but {@link InteractionResult#PASS} stops it, and the server does not hear of it. */
    public static void useBlock(BlockUseListener listener) {
        Events.cancel(InputEvent.InteractionKeyMappingTriggered.class, event -> {
            Minecraft client = Minecraft.getInstance();
            if (!event.isUseItem() || client.player == null || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return false;
            if (listener.use(client.player, client.player.level(), event.getHand(), hit) == InteractionResult.PASS) return false;
            event.setSwingHand(false);
            return true;
        });
    }

    /** The scroll wheel, before it changes the selected slot. Return true to keep the slot. */
    public static void scroll(DoublePredicate listener) {
        Events.cancel(InputEvent.MouseScrollingEvent.class, event -> listener.test(event./*? if >=1.20.2 {*//*? if forge {*//*getDeltaY*//*?} else {*//*getScrollDeltaY*//*?}*//*?} else {*/getScrollDelta/*?}*/()));
    }
}
