package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.entity.*;
import com.github.drewchase.fabric.transpo.menu.*;
import com.github.drewchase.fabric.transpo.network.*;
import com.github.drewchase.fabric.transpo.network.PortalPackets.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import com.github.drewchase.fabric.transpo.portal.*;
import com.github.drewchase.fabric.transpo.transfer.*;
import com.github.drewchase.fabric.transpo.config.Settings;
import net.minecraft.core.*;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import java.util.*;
public class PickedPortalTests extends PortalTests {
    static Portal make(Network n) { var p = std(w, next().offset(6, 0, 6), Axis.X); p.setTimes(Settings.PORTAL_DELAY.asInt(), Settings.PORTAL_COOLDOWN.asInt()); if (n != null) link(p, n); fill(p); return p; }
    static Object call(String m, Object... a) throws Exception { for (var x : PortalNetworking.class.getDeclaredMethods()) if (x.getName().equals(m)) { x.setAccessible(true); return x.invoke(null, a); } throw new RuntimeException(m); }
    static Object viewer(ServerPlayer p, Portal q) throws Exception { return NodeTests.viewer(p, new EntityPortalMenu(1, (EntityPortalControllerBlockEntity) w.getBlockEntity(q.controller().pos()), q, q.controller().pos())); }
    @SuppressWarnings("unchecked") static List<PortalPeer> peers(ServerPlayer p, Portal q) throws Exception { return (List<PortalPeer>) call("peers", sys(), q, viewer(p, q)); }
    static void pick(Portal from, Portal to) { from.setRouting(Routing.PICKED); from.setTarget(to == null ? null : to.controller()); }
    static Entity spawn(ServerLevel l, EntityType<?> t, Portal p) { var e = PortalTests.spawn(l, t, p); e.tickCount = 50; return e; }
    static void out(Entity e, Portal p) { var c = p.shape().center(); e.moveTo(c.x + 3, p.shape().min().getY(), c.z + 3, 0, 0); }
    static void start() { try { run(); } catch (Throwable e) { e.printStackTrace(); check("pick", false, e); } }
    static net.minecraft.world.item.DyeColor shown(Portal p) { return w.getBlockState(p.shape().min()).getValue(com.github.drewchase.fabric.transpo.block.EntityPortalBlock.COLOR); }
    static void colors() throws Exception {
        var red = net.minecraft.world.item.DyeColor.RED; var n = net(TransferType.ENTITY); var home = make(n); var mine = make(n); var base = make(n); var s = sys();
        check("the exit has the destination's color", s.color(home) == red && shown(home) == red, s.color(home)); check("each has its own", new HashSet<>(List.of(s.color(home), s.color(mine), s.color(base))).size() == 3, s.color(mine) + " " + s.color(base));
        check("leading home shows home", shown(mine) == red && shown(base) == red, shown(mine)); pick(home, mine);
        at(30, () -> { check("home shows the mine", shown(home) == s.color(mine), shown(home)); pick(home, base); }); at(60, () -> { check("switching changes it", shown(home) == s.color(base), shown(home)); mine.setColor(net.minecraft.world.item.DyeColor.BLACK); pick(home, mine); pick(base, null); });
        at(90, () -> { check("a chosen color shows at the other end", shown(home) == net.minecraft.world.item.DyeColor.BLACK, shown(home)); check("a portal leading nowhere shows its own", shown(base) == s.color(base), shown(base)); mine.setColor(null); check("back to a free one", s.color(mine) != s.color(home) && s.color(mine) != s.color(base) && !mine.isColorChosen(), s.color(mine)); mine.setColor(red); s.link(mine, n, player); check("a chosen one stays", s.color(mine) == red, "");
            var copy = new Portal(mine.controller()); copy.loadSettings(base.saveSettings()); check("the color is saved", copy.color() == s.color(base) && !copy.isColorChosen(), ""); });
        var big = net(TransferType.ENTITY); var seen = new HashSet<>(); Portal last = null; for (int i = 0; i < 17; i++) { last = make(big); if (i < 16) seen.add(s.color(last)); } eq("16 portals, 16 colors", 16, seen.size()); check("the 17th shares one", s.color(last) != null, s.color(last));
        var other = net(TransferType.ENTITY); var o1 = make(other); var o2 = make(other); var o3 = make(other); s.link(o3, n, player); check("unique after moving to another destination", s.color(o3) != s.color(home) && s.color(o3) != s.color(base), s.color(o3));
    }
    static void run() throws Exception {
        colors();
        check("defaults", new Portal(GlobalPos.of(w.dimension(), BlockPos.ZERO)).delay() == 2 && new Portal(GlobalPos.of(w.dimension(), BlockPos.ZERO)).cooldown() == 5 && new Portal(GlobalPos.of(w.dimension(), BlockPos.ZERO)).routing() == Routing.SHARED, "");
        var n = net(TransferType.ENTITY); var home = make(n); var mine = make(n); var base = make(n);
        check("home is exit", sys().exit(n.getId()) == home, ""); pick(home, mine);
        var pig = spawn(w, EntityType.PIG, home); var id = pig.getUUID();
        at(20, () -> into(pig, home));
        at(55, () -> { check("waits before the trip", near(pig, home), pig); eq("waiting is free", 100_000, mod(home).getAmount()); });
        at(66, () -> { check("picked: home leads to the mine", near(find(id), mine), find(id)); eq("picked: exact cost", 100_000 - PortalSystem.cost(home, mine), mod(home).getAmount()); });
        at(85, () -> into(find(id), mine));
        at(150, () -> check("cooldown holds", near(find(id), mine), ""));
        at(190, () -> check("then the wait starts over", near(find(id), mine), ""));
        at(215, () -> { check("the mine leads home without being set", near(find(id), home), find(id)); eq("one cost back", 100_000 - PortalSystem.cost(home, mine), mod(mine).getAmount()); });
        at(70, () -> { pick(home, base); var two = spawn(w, EntityType.COW, home); var i2 = two.getUUID(); into(two, home); at(120, () -> check("switched: now leads to the other base", near(find(i2), base), find(i2))); });
        var far = make(n); var far2 = make(n); pick(far, far2);
        at(20, () -> { var a = spawn(w, EntityType.SHEEP, far); into(a, far); at(50, () -> out(a, far)); at(55, () -> into(a, far)); at(85, () -> check("stepping out starts over", near(a, far), a)); at(86, () -> out(a, far)); at(140, () -> { check("stepping out cancels", near(a, far), a); eq("and costs nothing", 100_000, mod(far).getAmount()); a.discard(); }); });
        var quick = make(n); pick(quick, far2); quick.setTimes(0, 0); at(20, () -> { var a = spawn(w, EntityType.SHEEP, quick); var i = a.getUUID(); into(a, quick); at(26, () -> check("no wait set: at once", near(find(i), far2), find(i))); });
        var none = make(n); pick(none, null); at(20, () -> { var a = spawn(w, EntityType.SHEEP, none); into(a, none); at(100, () -> { check("a wait in progress counts", a.tickCount > 100, a.tickCount); check("nothing picked: stays", near(a, none), a); eq("and pays nothing", 100_000, mod(none).getAmount()); a.discard(); }); });
        pick(none, none); check("not itself", sys().picked(none) == null, ""); pick(none, null);
        var other = net(TransferType.ENTITY); var alien = make(other); pick(none, alien); check("not across destinations", sys().picked(none) == null, ""); pick(none, null);
        // a player who does not move after stepping in
        var walk = make(n); pick(walk, far2); var c = walk.shape().center(); ServerPlayer[] sp = new ServerPlayer[1]; at(10, () -> sp[0] = real("still", w, new Vec3(c.x - 3, walk.shape().min().getY(), c.z)));
        at(20, () -> { Game.teleport(sp[0], w, c.x, walk.shape().min().getY(), c.z, -90); drive(sp[0]); }); at(55, () -> check("player waits", near(sp[0], walk), sp[0].position())); at(66, () -> check("a still player travels", near(sp[0], far2), sp[0].position())); at(75, () -> server.getPlayerList().remove(sp[0]));
        // screen requests
        var me = (ServerPlayer) player; var stranger = TestPlatform.player(w, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "stranger")); NodeIndex.get(server).rename(mine.controller(), "Mine"); none.setRouting(Routing.PICKED);
        var mineList = peers(me, none); check("lists every other portal", mineList.size() == sys().entrances(n.getId()).size() && mineList.stream().noneMatch(PortalPeer::picked), mineList.size()); check("sorted by name", mineList.get(0).node().name().equals("Mine"), mineList.get(0)); var entry = mineList.stream().filter(p -> p.node().name().equals("Mine")).findFirst().orElseThrow(); check("knows its place", entry.node().pos().equals(Optional.of(mine.controller().pos())) && entry.open() && entry.cost() == PortalSystem.cost(none, mine), entry);
        check("strangers see no coordinates", peers(stranger, none).size() == mineList.size() && peers(stranger, none).stream().allMatch(p -> p.node().pos().isEmpty()), "");
        call("pick", new PickPortal(entry.node().id()), viewer(me, none)); check("picking works", sys().picked(none) == mine && peers(me, none).stream().filter(PortalPeer::picked).count() == 1, ""); call("pick", new PickPortal(987654), viewer(me, none)); check("unknown id changes nothing", sys().picked(none) == mine, "");
        call("rename", new RenamePortal("  Deep Mine  "), viewer(me, mine)); check("named from its own screen", NodeIndex.get(server).name(mine.controller()).equals("Deep Mine") && peers(me, none).stream().anyMatch(p -> p.node().name().equals("Deep Mine") && p.picked()), ""); check("its screen gets the name", ((PortalState) call("state", sys(), mine, me)).name().equals("Deep Mine"), ""); call("rename", new RenamePortal(" "), viewer(me, mine)); check("an empty name removes it", NodeIndex.get(server).name(mine.controller()).isEmpty(), ""); var lone = make(null); call("rename", new RenamePortal("Lone"), viewer(me, lone)); check("works before linking", NodeIndex.get(server).name(lone.controller()).equals("Lone"), "");
        var locked = net(TransferType.ENTITY); var l1 = make(locked); var l2 = make(locked); l1.setRouting(Routing.PICKED); int lid = peers(me, l1).get(0).node().id(); locked.set("locked", net.minecraft.world.item.Items.STONE, net.minecraft.world.item.DyeColor.RED, false);
        check("private: a stranger sees nothing", !locked.isPublic() && peers(stranger, l1).isEmpty(), locked.isPublic()); call("pick", new PickPortal(lid), viewer(stranger, l1)); check("private: a stranger picks nothing", l1.target() == null, ""); call("pick", new PickPortal(lid), viewer(me, l1)); check("the owner does", sys().picked(l1) == l2, "");
        none.setTimes(99, -3); check("times are limited", none.delay() == Settings.PORTAL_MAX_DELAY.get() && none.cooldown() == 0, ""); var copy = new Portal(none.controller()); copy.loadSettings(none.saveSettings()); check("settings survive a save", copy.save().equals(copy.save()) && copy.saveSettings().equals(none.saveSettings()) && copy.target().equals(mine.controller()) && copy.routing() == Routing.PICKED && copy.delay() == 10, copy.saveSettings());
        var old = none.saveSettings(); for (var k : List.of("routing", "target", "targetWorld", "delay", "cooldown")) old.remove(k); copy.loadSettings(old); check("older portals get the defaults", copy.routing() == Routing.SHARED && copy.target() == null && copy.delay() == 2 && copy.cooldown() == 5, "");
        at(230, () -> { w.removeBlock(mine.controller().pos(), false); check("a broken portal is no longer picked", sys().picked(none) == null, ""); });
    }
}
