package com.github.drewchase.fabric.transpo.client.render;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.block.BusLink;
import com.github.drewchase.fabric.transpo.block.TransferBusBlock;
import com.github.drewchase.fabric.transpo.block.entity.TransferBusBlockEntity;
import com.github.drewchase.fabric.transpo.bus.FaceMode;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the flare of each pulled or pushed bus side. The shapes come from the {@code _pull} and {@code _push} block
 * models, which face north. They are not part of the blockstates because of the number of states that would need.
 */
public class BusEndRenderer extends BlockDrawer<TransferBusBlockEntity> {
    private static final Direction[] DIRECTIONS = Direction.values();
    /** The corners of each face in the order the game uses, as from (0) or to (1) of x, y and z. */
    private static final int[][][] CORNERS = {
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}}
    };

    /** Per block, the quads of each direction for pull and then for push. New after every resource reload, like this renderer. */
    private final Map<Block, Quad[][][]> shapes = new IdentityHashMap<>();

    public BusEndRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    protected void draw(TransferBusBlockEntity bus, float partialTick, PoseStack pose, Shapes shapes, int light, int overlay) {
        BlockState state = bus.getBlockState();
        if (bus.getLevel() == null || !(state.getBlock() instanceof TransferBusBlock)) return;
        Quad[][][] shape = null;
        for (Direction direction : DIRECTIONS) {
            FaceMode mode = bus.end(direction);
            if (mode == FaceMode.IGNORE || state.getValue(TransferBusBlock.side(direction)) != BusLink.END) continue;
            if (shape == null) shape = shapes(state.getBlock());
            Quad[] quads = shape[mode == FaceMode.PULL ? 0 : 1][direction.ordinal()];
            shapes.add(pose, RenderType.solid(), (at, consumer) -> draw(quads, bus.getLevel(), at, consumer, light, overlay));
        }
    }

    private Quad[][][] shapes(Block block) {
        return shapes.computeIfAbsent(block, BusEndRenderer::load);
    }

    private static void draw(Quad[] quads, Level level, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay) {
        for (Quad quad : quads) {
            int color = Math.round(shade(level, quad.face) * 255) * 0x010101;
            for (int i = 0; i < 4; i++) {
                float[] corner = quad.corners[i];
                Vertices.block(consumer, pose, corner[0], corner[1], corner[2], color, corner[3], corner[4], overlay, light, quad.face.getStepX(), quad.face.getStepY(), quad.face.getStepZ());
            }
        }
    }

    private static float shade(Level level, Direction face) {
        //? if >=26.1 {
        /*return ((net.minecraft.client.multiplayer.ClientLevel) level).cardinalLighting().byFace(face);
        *///?} else
        return level.getShade(face, true);
    }

    private static Quad[][][] load(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        Quad[][][] shape = new Quad[2][DIRECTIONS.length][];
        for (int i = 0; i < 2; i++) {
            ResourceLocation model = Transpo.id("models/block/" + path + (i == 0 ? "_pull" : "_push") + ".json");
            JsonObject json = new JsonObject();
            try (Reader reader = /*? if >=1.19 {*/Minecraft.getInstance().getResourceManager().openAsReader(model)/*?} else {*//*new java.io.InputStreamReader(Minecraft.getInstance().getResourceManager().getResource(model).getInputStream(), java.nio.charset.StandardCharsets.UTF_8)*//*?}*/) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                Transpo.LOGGER.warn("Could not read the bus model {}", model, e);
            }
            for (Direction direction : DIRECTIONS) shape[i][direction.ordinal()] = quads(json, direction);
        }
        return shape;
    }

    private static Quad[] quads(JsonObject model, Direction direction) {
        List<Quad> quads = new ArrayList<>();
        if (!model.has("elements")) return new Quad[0];
        for (JsonElement element : model.getAsJsonArray("elements")) {
            JsonObject box = element.getAsJsonObject();
            float[][] ends = {numbers(box, "from"), numbers(box, "to")};
            for (Map.Entry<String, JsonElement> entry : box.getAsJsonObject("faces").entrySet()) {
                Direction side = Direction.byName(entry.getKey());
                JsonObject face = entry.getValue().getAsJsonObject();
                float[] uv = numbers(face, "uv");
                String texture = model.getAsJsonObject("textures").get(face.get("texture").getAsString().substring(1)).getAsString();
                TextureAtlasSprite sprite = Vertices.sprite(ResourceLocation.tryParse(texture));
                float[][] corners = new float[4][];
                for (int i = 0; i < 4; i++) {
                    int[] corner = CORNERS[side.ordinal()][i];
                    float[] point = turn(ends[corner[0]][0] / 16 - 0.5F, ends[corner[1]][1] / 16 - 0.5F, ends[corner[2]][2] / 16 - 0.5F, direction);
                    corners[i] = new float[]{point[0] + 0.5F, point[1] + 0.5F, point[2] + 0.5F,
                            Vertices.u(sprite, uv[i < 2 ? 0 : 2] / 16), Vertices.v(sprite, uv[i == 0 || i == 3 ? 1 : 3] / 16)};
                }
                float[] normal = turn(side.getStepX(), side.getStepY(), side.getStepZ(), direction);
                quads.add(new Quad(Vanilla.nearest(normal[0], normal[1], normal[2]), corners));
            }
        }
        return quads.toArray(Quad[]::new);
    }

    /** Turns a point of a north-facing model to another direction, the way the blockstates turn the pipes. */
    private static float[] turn(float x, float y, float z, Direction direction) {
        return switch (direction) {
            case NORTH -> new float[]{x, y, z};
            case SOUTH -> new float[]{-x, y, -z};
            case EAST -> new float[]{-z, y, x};
            case WEST -> new float[]{z, y, -x};
            case UP -> new float[]{x, -z, y};
            case DOWN -> new float[]{x, z, -y};
        };
    }

    private static float[] numbers(JsonObject json, String key) {
        JsonArray array = json.getAsJsonArray(key);
        float[] numbers = new float[array.size()];
        for (int i = 0; i < numbers.length; i++) numbers[i] = array.get(i).getAsFloat();
        return numbers;
    }

    private record Quad(Direction face, float[][] corners) {
    }
}
