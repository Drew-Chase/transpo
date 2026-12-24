package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.menu.*;
import com.github.drewchase.fabric.transpo.network.*;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.*;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import java.util.*;
public class WirelessControllerTests extends TestRig {
    static void call(String n, Object packet, ServerPlayer p, NetworkControllerMenu m) throws Exception { for (var x : ControllerNetworking.class.getDeclaredMethods()) if (x.getName().equals(n) && x.getParameterCount() == 2 && x.getParameterTypes()[0] == packet.getClass()) { x.setAccessible(true); try { x.invoke(null, packet, NodeTests.viewer(p, m)); } catch (java.lang.reflect.InvocationTargetException e) { if (!n.equals("create")) throw e; } return; } throw new RuntimeException(n); }
    static void build() { try {
        var other = FakePlayer.get(w, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "other")); var nets = TranspoNetworks.get(server); var me = (ServerPlayer) player; var item = TranspoRegistries.WIRELESS_UNIVERSAL_CONTROLLER;
        var f = new NetworkMenuFactory(null, List.of(TransferType.ITEM), 0, net.minecraft.network.chat.Component.literal("x"), u -> u.getItemInHand(InteractionHand.MAIN_HAND).is(TranspoRegistries.WIRELESS_ITEM_CONTROLLER)); var m = (NetworkControllerMenu) f.createMenu(1, player.getInventory(), player);
        me.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TranspoRegistries.WIRELESS_ITEM_CONTROLLER)); check("handheld menu", m.handheld() && m.stillValid(me) && m.target() == null, ""); me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); check("closes when put away", !m.stillValid(me), "");
        int before = nets.size(); call("create", new CreateNetwork(TransferType.ITEM, "Wire", new ResourceLocation("chest"), 3, true), me, m); eq("creates", before + 1, nets.size()); var n = nets.all().stream().filter(x -> x.getName().equals("Wire")).findFirst().get(); call("create", new CreateNetwork(TransferType.FLUID, "WireF", new ResourceLocation("chest"), 3, true), me, m); eq("other types refused", before + 1, nets.size());
        call("update", new UpdateNetwork(n.getId(), "Stolen", new ResourceLocation("chest"), 3, true), other, m); check("others cannot edit", n.getName().equals("Wire"), ""); call("delete", new DeleteNetwork(n.getId()), other, m); check("others cannot delete", nets.network(n.getId()) != null, ""); call("update", new UpdateNetwork(n.getId(), "Wire 2", new ResourceLocation("stone"), 4, false), me, m); check("owner edits", n.getName().equals("Wire 2") && !n.isPublic(), "");
        BlockPos p = next(); controller(w, p, TranspoRegistries.ITEM_NETWORK_CONTROLLER_BLOCK, ControllerMode.INPUT, null); call("link", new LinkNetwork(n.getId()), me, m); check("link does nothing", ControllerIndex.get(server).controllers(n.getId()).isEmpty(), ""); call("unlink", new UnlinkNetwork(TransferType.ITEM), me, m); check("buttons do nothing", !m.clickMenuButton(me, 1), ""); call("delete", new DeleteNetwork(n.getId()), me, m); check("owner deletes", nets.network(n.getId()) == null, "");
        check("cannot be placed", !(item instanceof BlockItem) && item.getMaxStackSize() == 1, ""); } catch (Throwable e) { e.printStackTrace(); check("wireless", false, e); } }
}
