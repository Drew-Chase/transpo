package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.storage.FluidKey;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.recipe.UpgradeRecipe;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import java.util.*;
public class RecipeTests extends TestRig {
    static CraftingContainer grid() { return new TransientCraftingContainer(new AbstractContainerMenu(null, 0) { public ItemStack quickMoveStack(Player p, int i) { return ItemStack.EMPTY; } public boolean stillValid(Player p) { return true; } }, 3, 3); }
    static String id(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }
    static ShapedRecipe recipe(String id) { return (ShapedRecipe) server.getRecipeManager().byKey(new ResourceLocation(id)).orElse(null); }
    static CraftingContainer fill(ShapedRecipe r) { var g = grid(); for (int i = 0; i < r.getIngredients().size(); i++) { var in = r.getIngredients().get(i); if (!in.isEmpty()) g.setItem(i / r.getWidth() * 3 + i % r.getWidth(), in.getItems()[0].copy()); } return g; }
    static Set<String> in(String id) { Set<String> s = new TreeSet<>(); for (var i : recipe(id).getIngredients()) for (var x : i.getItems()) s.add(id(x)); return s; }
    static boolean grounded(String id, Set<String> path) { if (id.startsWith("minecraft:")) return true; if (!id.startsWith("transpo:") || recipe(id) == null || !path.add(id)) return false; boolean ok = true; for (String s : in(id)) ok &= grounded(s, path); path.remove(id); return ok; }
    static ItemStack upgrade(ItemStack from, int tier) { var r = recipe(id(from).replaceAll("\\d$", "" + tier)); var g = fill(r); g.setItem(4, from.copy()); var found = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, g, w); return found.isPresent() ? found.get().assemble(g, server.registryAccess()) : ItemStack.EMPTY; }
    static ItemStack climb(ItemStack s, String what) { CompoundTag tag = s.getTag().copy(); for (int t = 2; t <= 4; t++) { s = upgrade(s, t); check(what + " tier " + t + " keeps contents", id(s).endsWith("tier_" + t) && tag.equals(s.getTag()) && s.getCount() == 1, s + " " + s.getTag()); } return s; }
    static void place(ItemStack s, BlockPos p) { w.setBlockAndUpdate(p.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()); ((BlockItem) s.getItem()).place(new BlockPlaceContext(w, player, InteractionHand.MAIN_HAND, s, new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false))); }
    static ItemStack with(net.minecraft.world.level.block.Block b, CompoundTag be) { var s = new ItemStack(b); s.addTagElement("BlockEntityTag", be); return s; }
    static void build() {
        int n = 0; for (Item item : BuiltInRegistries.ITEM) { String id = BuiltInRegistries.ITEM.getKey(item).toString(); if (!id.startsWith("transpo:")) continue; n++; var r = recipe(id); if (r == null) { check("recipe exists " + id, false, ""); continue; }
            var g = fill(r); var all = server.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, g, w); boolean bus = id.contains("bus") || id.contains("cable"); int want = bus || id.endsWith("portal_frame") ? 8 : id.contains("controller_block") ? 2 : id.contains("filter_mesh") ? 4 : 1; var out = all.isEmpty() ? ItemStack.EMPTY : all.get(0).assemble(g, server.registryAccess());
            check("craft " + id, all.size() == 1 && out.is(item) && out.getCount() == want, all.size() + " match, " + out); check("made of vanilla " + id, grounded(id, new HashSet<>()), "");
            var m = java.util.regex.Pattern.compile("(.*_tier_)([234])").matcher(id); if (m.matches()) { String prev = m.group(1) + (Integer.parseInt(m.group(2)) - 1); check("needs previous tier " + id, in(id).contains(prev) && (id.contains("core") || in(id).contains("transpo:transfer_core_tier_" + m.group(2))), in(id)); }
            boolean up = id.matches(".*(tank|pump|battery)_tier_[234]"); check("type " + id, up == r instanceof UpgradeRecipe, r.getClass().getSimpleName()); check("unlock " + id, server.getAdvancements().getAdvancement(new ResourceLocation("transpo:recipes/" + id.substring(8))) != null, "");
            var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer()); net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket.toNetwork(buf, r); var back = net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket.fromNetwork(buf); check("sync " + id, back.getClass() == r.getClass() && ((ShapedRecipe) back).matches(g, w), ""); }
        eq("transpo items", 47, n);
        CompoundTag water = new CompoundTag(), f = new CompoundTag(); f.put("variant", FluidKey.of(Fluids.WATER).save()); f.putLong("amount", 3 * 81000); water.put("Fluid", f);
        BlockPos p = next(); var tank = climb(with(TranspoRegistries.TANKS.get(0), water), "tank"); place(tank, p); eq("placed tank holds fluid", 3 * 81000, ((TankBlockEntity) w.getBlockEntity(p)).amount());
        var pump = climb(with(TranspoRegistries.PUMPS.get(0), water), "pump"); place(pump, p.east(4)); eq("placed pump holds fluid", 3 * 81000, ((PumpBlockEntity) w.getBlockEntity(p.east(4))).amount());
        var nw = net(TransferType.ENERGY); CompoundTag e = new CompoundTag(); e.putLong("Energy", 777_777); e.putUUID("NetworkId", nw.getId()); e.putString("network", nw.getName());
        var bat = climb(with(TranspoRegistries.NETWORK_BATTERIES.get(0), e), "battery"); place(bat, p.south(4)); eq("placed battery holds energy and link", 777_777, ix(nw));
        var named = new ItemStack(Items.DIAMOND); named.setHoverName(net.minecraft.network.chat.Component.literal("x")); var g = fill(recipe("transpo:fluid_tank_tier_4")); g.setItem(0, named); check("named metal does not leak its tag", !recipe("transpo:fluid_tank_tier_4").assemble(g, server.registryAccess()).hasTag(), "");
        g = fill(recipe("transpo:fluid_tank_tier_3")); g.setItem(4, new ItemStack(TranspoRegistries.TANKS.get(0))); check("tiers cannot be skipped", server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, g, w).isEmpty(), "");
    }
    static long ix(Network n) { var p = BatteryIndex.get(server).pool(n.getId()); return p == null ? -1 : p.getAmount(); }
}
