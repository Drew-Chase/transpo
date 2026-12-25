package com.github.drewchase.fabric.transpo.test;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import com.github.drewchase.fabric.transpo.compat.ItemData;
import com.github.drewchase.fabric.transpo.compat.StackData;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.AttributeKey;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.20.2 {
/*import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.crafting.RecipeHolder;
*///?}
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
//? if >=1.20.3
/*import net.minecraft.nbt.NbtAccounter;*/
//? if >=1.20.5 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.crafting.Recipe;
*///?}

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** What the checks do with the game itself, for the version they are built for. */
final class Game {
    private Game() {
    }

    static ResourceLocation id(String id) {
        return ResourceLocation.tryParse(id);
    }

    /** What the block in an item holds. Empty instead of null. */
    static CompoundTag block(ItemStack stack) {
        CompoundTag tag = StackData.block(stack);
        //? if >=1.20.5
        /*if (tag != null) tag.remove("id");*/
        return tag == null ? new CompoundTag() : tag;
    }

    static ItemStack holding(Block block, CompoundTag tag) {
        ItemStack stack = new ItemStack(block);
        //? if >=1.21.9 {
        /*stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(((EntityBlock) block).newBlockEntity(BlockPos.ZERO, block.defaultBlockState()).getType(), tag.copy()));
        *///?} elif >=1.21.6 {
        /*CompoundTag data = tag.copy();
        data.putString("id", String.valueOf(net.minecraft.world.level.block.entity.BlockEntityType.getKey(((EntityBlock) block).newBlockEntity(BlockPos.ZERO, block.defaultBlockState()).getType())));
        stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(data));
        *///?} elif >=1.20.5 {
        /*BlockItem.setBlockEntityData(stack, ((EntityBlock) block).newBlockEntity(BlockPos.ZERO, block.defaultBlockState()).getType(), tag.copy());
        *///?} else
        stack.addTagElement("BlockEntityTag", tag.copy());
        return stack;
    }

    /** Everything that tells a stack apart from a plain one, or null. */
    static ItemData data(ItemStack stack) {
        return ItemData.of(stack);
    }

    static void name(ItemStack stack, String name) {
        //? if >=1.20.5 {
        /*stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        *///?} else
        stack.setHoverName(Component.literal(name));
    }

    /** A click with whatever the main hand holds. Returns whether the block did something. */
    static boolean use(ServerLevel level, Player player, BlockHitResult hit) {
        var state = level.getBlockState(hit.getBlockPos());
        //? if >=1.20.5 {
        /*return state.useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
        *///?} else
        return state.use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    static CompoundTag save(BlockEntity blockEntity) {
        //? if >=1.20.5 {
        /*return blockEntity.saveWithFullMetadata(blockEntity.getLevel().registryAccess());
        *///?} else
        return blockEntity.saveWithFullMetadata();
    }

    static BlockEntity reload(BlockEntity blockEntity) {
        //? if >=1.20.5 {
        /*var registries = blockEntity.getLevel().registryAccess();
        return BlockEntity.loadStatic(blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity.saveWithFullMetadata(registries), registries);
        *///?} else
        return BlockEntity.loadStatic(blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity.saveWithFullMetadata());
    }

    static CompoundTag read(String file) throws IOException {
        try (InputStream in = Files.newInputStream(Path.of(file))) {
            return NbtIo.readCompressed(in/*? if >=1.20.3 {*//*, NbtAccounter.unlimitedHeap()*//*?}*/);
        }
    }

    /** A player who can play, unlike the fake ones. */
    static class RealPlayer extends ServerPlayer {
        RealPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
            super(server, level, profile/*? if >=1.20.2 {*//*, ClientInformation.createDefault()*//*?} elif <1.19.3 && >=1.19 {*//*, null*//*?}*/);
        }
    }

    //? if <1.19.4 || (forge && >=1.20.2) {
    /*/^* Stands in for a player without being online. ^/
    static final class Stranger extends RealPlayer {
        Stranger(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile);
            net.minecraft.network.Connection connection = new net.minecraft.network.Connection(PacketFlow.SERVERBOUND);
            EmbeddedChannel channel = new EmbeddedChannel(connection);
            playing(channel);
            new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, this/^? if >=1.20.5 {^//^, CommonListenerCookie.createInitial(profile, false)^//^?} elif >=1.20.2 {^//^, CommonListenerCookie.createInitial(profile)^//^?}^/);
            // As with the players that other loaders make up, nobody gets to see a screen. Forge 26 would throw while it places a block.
            /^? if forge && >=1.20.2 {^//^channel.close();^//^?}^/
        }

        @Override
        public void tick() {
        }

        @Override
        public boolean isInvulnerableTo(/^? if >=1.21.2 {^//^ServerLevel level, ^//^?}^/net.minecraft.world.damagesource.DamageSource source) {
            return true;
        }
    }

    *///?}
    /** Skips the login, which nobody is there to answer. */
    private static void playing(EmbeddedChannel channel) {
        //? if >=1.20.2 && <1.20.5 {
        /*channel.attr(Connection.ATTRIBUTE_SERVERBOUND_PROTOCOL).set(net.minecraft.network.ConnectionProtocol.PLAY.codec(PacketFlow.SERVERBOUND));
        channel.attr(Connection.ATTRIBUTE_CLIENTBOUND_PROTOCOL).set(net.minecraft.network.ConnectionProtocol.PLAY.codec(PacketFlow.CLIENTBOUND));
        *///?}
    }

    /** What was sent to the player who joined last. */
    static EmbeddedChannel sent;

    /** Whether the player who joined last was told to play a sound since the last question. */
    static boolean heard(net.minecraft.sounds.SoundEvent sound) {
        boolean heard = false;
        for (Object packet; (packet = sent.readOutbound()) != null; ) {
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket played && played.getSound()/*? if >=1.19.3 {*/.value()/*?}*/ == sound) heard = true;
        }
        return heard;
    }

    static void operator(MinecraftServer server, ServerPlayer player, boolean operator) {
        var who = player./*? if >=1.21.9 {*//*nameAndId*//*?} else {*/getGameProfile/*?}*/();
        if (operator) server.getPlayerList().op(who);
        else server.getPlayerList().deop(who);
    }

    /** Someone who may use commands such as /gamemode, or only those for everyone. */
    static net.minecraft.commands.CommandSourceStack allow(net.minecraft.commands.CommandSourceStack source, boolean operator) {
        //? if >=1.21.11 {
        /*return source.withPermission(operator ? net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER : net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS);
        *///?} else
        return source.withPermission(operator ? 2 : 0);
    }

    /** Joins without anyone on the other end of the connection. */
    static void join(MinecraftServer server, ServerPlayer player) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(new ChannelInitializer<>() {
            @Override
            protected void initChannel(Channel channel) {
                channel.pipeline().addLast("packet_handler", connection);
            }
        });
        // Old Forge wants to know from the handshake, which never happened, that this client has no mods.
        channel.attr(AttributeKey.<String>valueOf("fml:netversion")).set("NONE");
        playing(channel);
        sent = channel;
        server.getPlayerList().placeNewPlayer(connection, player/*? if >=1.20.5 {*//*, CommonListenerCookie.createInitial(player.getGameProfile(), false)*//*?} elif >=1.20.2 {*//*, CommonListenerCookie.createInitial(player.getGameProfile())*//*?}*/);
    }

    static CraftingRecipe recipe(MinecraftServer server, String id) {
        return (CraftingRecipe) server.getRecipeManager().byKey(/*? if >=1.21.2 {*//*net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, id(id))*//*?} else {*/id(id)/*?}*/)/*? if >=1.20.2 {*//*.map(RecipeHolder::value)*//*?}*/.orElse(null);
    }

    static List<CraftingRecipe> matching(ServerLevel level, CraftingContainer grid) {
        //? if >=1.21.2 {
        /*return level.getServer().getRecipeManager().getRecipes().stream().map(RecipeHolder::value).filter(recipe -> recipe instanceof CraftingRecipe crafting && crafting.matches(grid.asCraftInput(), level)).map(recipe -> (CraftingRecipe) recipe).toList();
        *///?} elif >=1.21 {
        /*return level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid.asCraftInput(), level).stream().map(RecipeHolder::value).toList();
        *///?} elif >=1.20.2 {
        /*return level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level).stream().map(RecipeHolder::value).toList();
        *///?} else
        return level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level);
    }

    /** What fits in each place of a recipe, in order. Empty for a place that stays empty. */
    static List<List<ItemStack>> ingredients(CraftingRecipe crafting, ServerLevel level) {
        //? if >=26.1 {
        /*var context = net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(level);
        return ((net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay) crafting.display().get(0)).ingredients().stream().map(place -> place.resolveForStacks(context)).toList();
        *///?} else {
        ShapedRecipe recipe = (ShapedRecipe) crafting;
        //? if >=1.21.2 {
        /*return recipe.getIngredients().stream().map(place -> place.map(ingredient -> ingredient.items()/^? if >=1.21.4 {^//^.toList()^//^?}^/.stream().map(ItemStack::new).toList()).orElse(List.of())).toList();
        *///?} else
        return recipe.getIngredients().stream().map(ingredient -> List.of(ingredient.getItems())).toList();
        //?}
    }

    static int width(CraftingRecipe recipe) {
        //? if >=26.1 {
        /*return ((net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay) recipe.display().get(0)).width();
        *///?} else
        return ((ShapedRecipe) recipe).getWidth();
    }

    static <E extends Entity> E create(EntityType<E> type, ServerLevel level) {
        return type.create(level/*? if >=1.21.2 {*//*, net.minecraft.world.entity.EntitySpawnReason.COMMAND*//*?}*/);
    }

    static java.util.List<net.minecraft.world.item.ItemStack> drops(net.minecraft.world.level.block.state.BlockState state, ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        return net.minecraft.world.level.block.Block.getDrops(state, level, pos, blockEntity, null, net.minecraft.world.item.ItemStack.EMPTY);
    }

    static net.minecraft.world.level.material.FluidState flowingWater() {
        return net.minecraft.world.level.material.Fluids./*? if >=26.4 {*//*WATER.getFlowing(4)*//*?} else {*/FLOWING_WATER.getFlowing(4, false)/*?}*/;
    }

    /** Nothing can hurt it. */
    static void protect(Entity entity) {
        entity./*? if >=26.3 {*//*setPermanentlyInvulnerable*//*?} else {*/setInvulnerable/*?}*/(true);
    }

    static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw) {
        player.teleportTo(level, x, y, z, /*? if >=1.21.2 {*//*java.util.Set.of(), *//*?}*/yaw, 0/*? if >=1.21.2 {*//*, false*//*?}*/);
    }

    /** What the player holds after using an item in the air. */
    static ItemStack useItem(ItemStack stack, ServerLevel level, Player player) {
        //? if >=1.21.2 {
        /*return stack.use(level, player, InteractionHand.MAIN_HAND) instanceof net.minecraft.world.InteractionResult.Success success && success.heldItemTransformedTo() != null ? success.heldItemTransformedTo() : player.getMainHandItem();
        *///?} else
        return stack.use(level, player, InteractionHand.MAIN_HAND).getObject();
    }

    /** What the block does to an entity in it. */
    static void inside(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Entity entity) {
        state.entityInside(level, pos, entity/*? if >=1.21.5 {*//*, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP*//*?}*//*? if >=1.21.10 {*//*, true*//*?}*/);
    }

    static boolean matches(CraftingRecipe recipe, CraftingContainer grid, ServerLevel level) {
        return recipe.matches(grid/*? if >=1.21 {*//*.asCraftInput()*//*?}*/, level);
    }

    static ItemStack craft(CraftingRecipe recipe, CraftingContainer grid, ServerLevel level) {
        return recipe.assemble(grid/*? if >=1.21 {*//*.asCraftInput()*//*?}*//*? if >=1.19.4 && <26.1 {*/, level.registryAccess()/*?}*/);
    }

    /** The recipe as a client receives it. */
    static CraftingRecipe sent(CraftingRecipe recipe, MinecraftServer server) {
        //? if forge && >=1.21.2 {
        /*// This Forge cannot write empty places, and Minecraft no longer sends recipes.
        return recipe;
        *///?} elif >=1.20.5 {
        /*RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        Recipe.STREAM_CODEC.encode(buffer, recipe);
        return (CraftingRecipe) Recipe.STREAM_CODEC.decode(buffer);
        *///?} elif >=1.20.2 {
        /*FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        new ClientboundUpdateRecipesPacket(List.of(new RecipeHolder<>(id("transpo:sent"), recipe))).write(buffer);
        return (CraftingRecipe) new ClientboundUpdateRecipesPacket(buffer).getRecipes().get(0).value();
        *///?} else {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        ClientboundUpdateRecipesPacket.toNetwork(buffer, recipe);
        return (CraftingRecipe) ClientboundUpdateRecipesPacket.fromNetwork(buffer);
        //?}
    }

    /** Takes the names of 1.20.1. */
    static void rule(MinecraftServer server, String name, boolean value) {
        //? if >=1.21.11 {
        /*String rule = java.util.Map.of("doMobSpawning", "spawn_mobs", "doTileDrops", "block_drops", "doDaylightCycle", "advance_time", "doWeatherCycle", "advance_weather", "sendCommandFeedback", "send_command_feedback", "logAdminCommands", "log_admin_commands").get(name);
        *///?} else
        String rule = name;
        command(server, "gamerule " + rule + " " + value);
    }

    /** Without the command, which would ask Mojang for the player. */
    static void operator(MinecraftServer server, com.mojang.authlib.GameProfile player, boolean operator) {
        var id = /*? if >=1.21.9 {*//*new net.minecraft.server.players.NameAndId(player)*//*?} else {*/player/*?}*/;
        if (operator) server.getPlayerList().op(id);
        else server.getPlayerList().deop(id);
    }

    static void command(MinecraftServer server, String command) {
        server.getCommands()./*? if >=1.19 {*/performPrefixedCommand/*?} else {*//*performCommand*//*?}*/(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** What the server offers a player who typed this. */
    static List<String> suggestions(net.minecraft.server.level.ServerPlayer player, String typed) {
        //? if >=26.4 {
        /*var offered = TestRig.server.getCommands().suggestionBox().parse(typed, new net.minecraft.commands.ServerPlayerSuggestionContext(player)).computeSuggestions();
        *///?} else {
        var dispatcher = TestRig.server.getCommands().getDispatcher();
        var offered = dispatcher.getCompletionSuggestions(dispatcher.parse(typed, player.createCommandSourceStack()));
        //?}
        return offered.join().getList().stream().map(com.mojang.brigadier.suggestion.Suggestion::getText).toList();
    }

    static boolean hasAdvancement(MinecraftServer server, String id) {
        return server.getAdvancements()./*? if >=1.20.2 {*//*get*//*?} else {*/getAdvancement/*?}*/(id(id)) != null;
    }
}
