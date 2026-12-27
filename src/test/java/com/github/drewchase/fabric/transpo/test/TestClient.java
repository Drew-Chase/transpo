package com.github.drewchase.fabric.transpo.test;

import com.github.drewchase.fabric.transpo.storage.Moves;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
//? if >=1.19.3 {
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
//?} else {
/*import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.DataPackConfig;
*///?}
//? if >=1.19 {
import net.minecraft.world.level.levelgen.presets.WorldPresets;
//?} else {
/*import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
*///?}
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Creates a flat world, plays the steps of {@link ClientSteps} and closes the game. Everything that depends on the
 * Minecraft version is in this class. Does nothing without -Dtranspo.test=client.
 */
public class TestClient  {
    private static final int SETTLE = 12;
    /** How long a slow computer may take for what usually happens within {@link #SETTLE}. */
    private static final int PATIENCE = 200;

    private final Queue<Step> steps = new ArrayDeque<>();
    private Minecraft client;
    private boolean created;
    private int wait = 40;
    /** Only while the steps are written down. */
    private boolean sneaking;
    private int waited;
    /** Set at the start of the next frame, when the one before it is drawn. */
    private volatile boolean drawn;
    private boolean lit;
    private int answered;
    private volatile int shots;
    private volatile int missing;

    public void start() {
        if (!System.getProperty("transpo.test", "").equals("client")) return;
        server(server -> {
            for (String rule : List.of("sendCommandFeedback", "logAdminCommands", "doDaylightCycle", "doMobSpawning", "doWeatherCycle")) Game.rule(server, rule, false);
        });
        // The first animals can be there before the rule is.
        commands("time set noon", "kill @e[type=!player]");
        client = Minecraft.getInstance();
        ClientSteps.script(this);
        com.github.drewchase.fabric.transpo.platform.ClientEvents.tick(ignored -> tick());
    }

    private void tick() {
        if (!created && client.getOverlay() == null && client.screen instanceof TitleScreen) {
            created = true;
            // Builds changed blocks nearby before the next frame. Otherwise they appear whenever another thread is done, and nothing says for sure when.
            client.options.prioritizeChunkUpdates/*? if >=1.19 {*/().set(PrioritizeChunkUpdates.NEARBY)/*?} else {*//* = PrioritizeChunkUpdates.NEARBY*//*?}*/;
            createWorld();
        }
        if (client.player == null || client.level == null || wait-- > 0) return;
        Step step = steps.peek();
        if (step != null && !step.ready().getAsBoolean() && waited++ < PATIENCE) {
            wait = 0;
            return;
        }
        if (step != null && waited > PATIENCE) System.out.println("RIG gave up waiting for " + step.name() + " after " + shots + " pictures and checks");
        // Whatever took long is given the usual time as well.
        if (step != null && step.settles() && waited > 0 && waited < PATIENCE) {
            waited = PATIENCE;
            wait = SETTLE;
            return;
        }
        waited = 0;
        steps.poll();
        if (step == null) {
            System.out.println("RIG DONE passed=" + shots + " failed=" + missing);
            client.stop();
            return;
        }
        wait = step.ticks();
        try {
            step.action().run();
        } catch (RuntimeException e) {
            fail("step", e);
        }
    }

    private void fail(String name, Object detail) {
        missing++;
        System.out.println("RIG FAIL " + name + "  " + detail);
        if (detail instanceof Throwable error) error.printStackTrace();
    }

    private void createWorld() {
        //? if >=26.1 {
        /*LevelSettings settings = new LevelSettings("test", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        *///?} else {
        LevelSettings settings = new LevelSettings("test", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(/*? if >=1.21.2 {*//*WorldDataConfiguration.DEFAULT.enabledFeatures()*//*?}*/), /*? if >=1.19.3 {*/WorldDataConfiguration/*?} else {*//*DataPackConfig*//*?}*/.DEFAULT);
        //?}
        String name = "test" + System.currentTimeMillis();
        //? if >=1.19.3 {
        client.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(1, false, false),
                access -> access./*? if >=1.21.2 {*//*lookupOrThrow*//*?} else {*/registryOrThrow/*?}*/(Registries.WORLD_PRESET)./*? if >=1.21.2 {*//*getOrThrow*//*?} else {*/getHolderOrThrow/*?}*/(WorldPresets.FLAT).value().createWorldDimensions()/*? if >=1.20.3 {*//*, null*//*?}*/);
        //?} elif >=1.19 {
        /*RegistryAccess.Frozen access = RegistryAccess.builtinCopy().freeze();
        client.createWorldOpenFlows().createFreshLevel(name, settings, access, access.registryOrThrow(Registry.WORLD_PRESET_REGISTRY).getHolderOrThrow(WorldPresets.FLAT).value().createWorldGenSettings(1, false, false));
        *///?} else {
        /*RegistryAccess.Frozen access = RegistryAccess.BUILTIN.get();
        var structures = access.registryOrThrow(Registry.STRUCTURE_SET_REGISTRY);
        var flat = new FlatLevelSource(structures, FlatLevelGeneratorSettings.getDefault(access.registryOrThrow(Registry.BIOME_REGISTRY), structures));
        client.createLevel(name, settings, access, new WorldGenSettings(1, false, false, WorldGenSettings.withOverworld(access.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY), net.minecraft.world.level.dimension.DimensionType.defaultDimensions(access, 1), flat)));
        *///?}
    }

    private TestClient then(int wait, Runnable action) {
        return then(() -> true, wait, action);
    }

    /** Does something as soon as it is possible. */
    private TestClient then(BooleanSupplier ready, int wait, Runnable action) {
        steps.add(new Step(ready, wait, action, true));
        return this;
    }

    /** Waits until the server had time to answer. It stands still while a screen pauses the game. */
    private void answer() {
        then(0, () -> answered = client.getSingleplayerServer().getTickCount() + 3);
        steps.add(new Step(() -> client.isPaused() || client.getSingleplayerServer().getTickCount() >= answered, 0, () -> {
        }, false));
    }

    /** Waits until all chunks that came have their light. Only a few get it in each frame, and up to 1.19.4 no changed block is drawn in the others. */
    private void light() {
        then(0, () -> {
            lit = false;
            client.level.queueLightUpdate(() -> lit = true);
        });
        steps.add(new Step(() -> lit, 0, () -> {
        }, false));
    }

    /**
     * Builds what is near the player once more. After a teleport, Minecraft sorts see-through blocks on another thread. Up to 1.21.5, a sort of
     * what was there before can end after the blocks were built again. Then new ones, such as tanks, are missing until the player moves.
     */
    private void rebuild() {
        then(0, () -> {
            SectionPos at = SectionPos.of(client.player.blockPosition());
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) client.level.setSectionDirtyWithNeighbors(at.x() + x, at.y(), at.z() + z);
        });
    }

    /** Whether no chunk waits to be built. */
    private boolean hasBuiltAll() {
        //? if >=1.21.6 && <1.21.9 {
        /*// These versions count what waits, but forget to take off what was cancelled. After that they never say that they are done, so this looks into the list.
        var dispatcher = client.levelRenderer.getSectionRenderDispatcher();
        if (dispatcher == null || dispatcher.getToUpload() > 0) return false;
        try {
            Object queue = field(dispatcher, net.minecraft.client.renderer.chunk.CompileTaskDynamicQueue.class);
            boolean empty = ((List<?>) field(queue, List.class)).isEmpty();
            if (empty && dispatcher.getCompileQueueSize() > 0 && !miscounted) {
                miscounted = true;
                System.out.println("RIG the game miscounts its chunks: " + dispatcher.getCompileQueueSize());
            }
            return empty;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        *///?} else {
        return client.levelRenderer./*? if >=1.20.2 {*//*hasRenderedAllSections*//*?} else {*/hasRenderedAllChunks/*?}*/();
        //?}
    }

    //? if >=1.21.6 && <1.21.9 {
    /*private boolean miscounted;

    /^* Finds a field by its type, because its name differs in the game that players have. ^/
    private static Object field(Object owner, Class<?> type) throws ReflectiveOperationException {
        for (Field field : owner.getClass().getDeclaredFields()) {
            if (field.getType() != type) continue;
            field.setAccessible(true);
            return field.get(owner);
        }
        throw new NoSuchFieldException(type.getName());
    }
    *///?}

    /** Waits until everything is drawn as it is now. A slow computer does up to ten ticks for one frame, so ticks say nothing about that. */
    private void frame() {
        // Only what comes from another thread waits for the next frame.
        then(0, () -> {
            drawn = false;
            CompletableFuture.runAsync(() -> client.execute(() -> drawn = true));
        });
        steps.add(new Step(() -> drawn, 0, () -> {
        }, false));
    }

    void pause(int ticks) {
        then(ticks, () -> {
        });
    }

    void server(Consumer<MinecraftServer> action) {
        then(SETTLE, () -> client.getSingleplayerServer().execute(() -> {
            try {
                action.accept(client.getSingleplayerServer());
            } catch (RuntimeException e) {
                fail("server step", e);
            }
        }));
    }

    void commands(String... commands) {
        server(server -> {
            for (String command : commands) server.getCommands()./*? if >=1.19 {*/performPrefixedCommand/*?} else {*//*performCommand*//*?}*/(server.createCommandSourceStack().withSuppressedOutput(), command);
        });
    }

    TestClient hold(String item) {
        commands("item replace entity @a weapon.mainhand with " + item);
        String id = item.contains(":") ? item : "minecraft:" + item;
        return then(() -> Game.id(id).equals(BuiltInRegistries.ITEM.getKey(client.player.getMainHandItem().getItem())), 0, () -> {
        });
    }

    /** Right-clicks a block with whatever is held. The next picture fails if that opens no screen. */
    TestClient use(BlockPos pos) {
        return thenHide(() -> client.gameMode.useItemOn(client.player, /*? if <1.19 {*//*client.level, *//*?}*/InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    /**
     * Presses the real key on the north side of a block, so everything happens that happens for a player: the client decides
     * first, and what the block does not want goes to the item in the hand. {@link #use} only tells the block.
     */
    TestClient press(BlockPos pos) {
        // The eyes are 1.62 above the feet, or 1.27 while sneaking, two blocks away from the middle.
        commands("tp @a " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() - 1.5) + " 0 " + Math.toDegrees(Math.atan2(sneaking ? 0.77 : 1.12, 2)));
        // The server ignores the key until the client is where it was sent.
        answer();
        frame();
        then(() -> client.screen == null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos), SETTLE, () -> {
            if (!(client.hitResult instanceof BlockHitResult aimed) || !aimed.getBlockPos().equals(pos)) fail("aim at " + pos, (client.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : client.hitResult) + " " + client.screen);
            KeyMapping.click(client.options.keyUse.getDefaultKey());
        });
        pause(SETTLE);
        return this;
    }

    /** Checks something on the server. */
    TestClient expect(String name, Predicate<MinecraftServer> check) {
        answer();
        server(server -> {
            if (check.test(server)) shots++;
            else fail(name, "");
        });
        return this;
    }

    /** Checks what the player sees. */
    TestClient sees(String name, Predicate<Minecraft> check) {
        return then(() -> check.test(client), SETTLE, () -> {
            if (check.test(client)) shots++;
            else fail(name, client.screen);
        });
    }

    /** A screen puts the cursor in the middle, so it moves away again before the picture. */
    private TestClient thenHide(Runnable action) {
        then(3, action);
        moveMouse(1, 1);
        pause(SETTLE);
        return this;
    }

    TestClient useItem() {
        return thenHide(() -> client.gameMode.useItem(client.player, /*? if <1.19 {*//*client.level, *//*?}*/InteractionHand.MAIN_HAND));
    }

    TestClient sneak(boolean down) {
        sneaking = down;
        return then(SETTLE, () -> client.options.keyShift.setDown(down));
    }

    static void open(@Nullable Screen screen) {
        Minecraft.getInstance()./*? if >=26.2 {*//*gui.*//*?}*/setScreen(screen);
    }

    TestClient show(Runnable action) {
        return then(SETTLE, action);
    }

    /** Clicks at a point of a centered panel with this size. */
    TestClient click(int width, int height, double x, double y) {
        return then(() -> client.screen != null, SETTLE, () -> clickNow(width, height, x, y));
    }

    private void clickNow(int width, int height, double x, double y) {
        double left = (client.screen.width - width) / 2 + x;
        double top = (client.screen.height - height) / 2 + y;
        //? if >=1.21.9 {
        /*var event = new net.minecraft.client.input.MouseButtonEvent(left, top, new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
        client.screen.mouseClicked(event, false);
        client.screen.mouseReleased(event);
        *///?} else {
        client.screen.mouseClicked(left, top, 0);
        client.screen.mouseReleased(left, top, 0);
        //?}
    }

    TestClient type(int width, int height, double x, double y, String text) {
        return then(() -> client.screen != null, SETTLE, () -> {
            clickNow(width, height, x, y);
            //? if >=26.1 {
            /*for (char character : text.toCharArray()) client.screen.charTyped(new net.minecraft.client.input.CharacterEvent(character));
            *///?} else {
            for (char character : text.toCharArray()) client.screen.charTyped(/*? if >=1.21.9 {*//*new net.minecraft.client.input.CharacterEvent(character, 0)*//*?} else {*/character, 0/*?}*/);
            //?}
        });
    }

    TestClient escape() {
        return then(SETTLE, () -> {
            if (client.screen != null) client.screen.keyPressed(/*? if >=1.21.9 {*//*new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, 0/^? if >=26.4 {^//^, false^//^?}^/)*//*?} else {*/256, 0, 0/*?}*/);
        });
    }

    void scale(int scale) {
        then(SETTLE, () -> {
            client.options.guiScale/*? if >=1.19 {*/().set(scale)/*?} else {*//* = scale*//*?}*/;
            client./*? if >=26.1 {*//*resizeGui*//*?} else {*/resizeDisplay/*?}*/();
        });
    }

    /** Takes a picture. Its name says whether a screen must be open: pictures of the world start with "world". */
    TestClient shot(String name) {
        boolean world = name.startsWith("world");
        then(() -> world == (client.screen == null), 4, () -> {
        });
        answer();
        frame();
        if (world) {
            // What is further away comes from other threads. While one of them is busy, nothing waits in line, so this asks more than once.
            for (int i = 0; i < 3; i++) {
                light();
                if (i == 1) rebuild();
                frame();
                then(this::hasBuiltAll, 0, () -> {
                    // These versions can lose chunks that are finished while they look for the visible ones, so they look again.
                    //? if <1.20.2
                    client.levelRenderer.needsUpdate();
                });
                frame();
            }
        } else {
            // Opening a screen puts the cursor in the middle, and the window says so only after the next frame.
            frame();
            moveMouse(1, 1);
            frame();
        }
        frame();
        return then(4, () -> {
            if (world == (client.screen != null)) fail(name, "screen " + client.screen);
            else shots++;
            Screenshot.grab(client.gameDirectory, name + ".png", client.getMainRenderTarget(), /*? if >=1.21.6 {*//*1, *//*?}*/message -> {
            });
        });
    }

    /** Moves the real cursor out of the way, so nothing is hovered by accident. */
    private void moveMouse(double x, double y) {
        then(0, () -> {
            double[] position = {x, y};
            int next = 0;
            try {
                for (Field field : MouseHandler.class.getDeclaredFields()) {
                    if (field.getType() != double.class || Modifier.isStatic(field.getModifiers()) || next == 2) continue;
                    field.setAccessible(true);
                    field.setDouble(client.mouseHandler, position[next++]);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** What settles gets some more time once it is ready, if it had to wait for that. */
    private record Step(BooleanSupplier ready, int ticks, Runnable action, boolean settles, String name) {
        private Step(BooleanSupplier ready, int ticks, Runnable action, boolean settles) {
            this(ready, ticks, action, settles, caller());
        }

        /** The lines that added it, for the log. */
        private static String caller() {
            StringBuilder lines = new StringBuilder();
            for (StackTraceElement line : new Throwable().getStackTrace()) {
                if (line.getClassName().contains("$") || line.getMethodName().equals("then")) continue;
                lines.append(lines.isEmpty() ? "" : " < ").append(line.getMethodName()).append(':').append(line.getLineNumber());
                if (line.getMethodName().equals("script")) break;
            }
            return lines.toString();
        }
    }
}
