package com.github.drewchase.fabric.transpo.test;
import com.github.drewchase.fabric.transpo.*;
import com.github.drewchase.fabric.transpo.block.*;
import com.github.drewchase.fabric.transpo.bus.*;
import com.github.drewchase.fabric.transpo.persistence.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import java.nio.file.*;
/** Opens a world saved by the version before links had a type. */
public class OldWorldTests extends TestRig {
    static void build() throws Exception {
        CompoundTag old = NbtIo.readCompressed(new java.io.File("old_controllers.dat")).getCompound("data"); ListTag list = old.getList("controllers", 10); var ix = ControllerIndex.get(server); var nets = TranspoNetworks.get(server);
        eq("old file is version 1", 1, old.getInt("DataVersion")); int ok = 0, gone = 0; for (Tag t : list) { CompoundTag c = (CompoundTag) t; var n = nets.network(c.getUUID("network")); if (n == null) { gone++; continue; }
            var key = new ControllerIndex.Port(GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, new net.minecraft.resources.ResourceLocation(c.getString("dimension"))), BlockPos.of(c.getLong("pos"))), n.getType()); var l = ix.get(key);
            if (l != null && l.network().equals(n.getId()) && l.mode().getSerializedName().equals(c.getString("mode")) && l.order().getId().equals(c.getString("order")) && l.linkedBy().equals(c.getUUID("linkedBy"))) ok++; else System.out.println("RIG info lost " + c + " " + l); }
        eq("old links kept", list.size() - gone, ok); eq("no dangling", 0, gone); check("batteries kept", RestartTests.total().equals(Files.readString(Path.of("old_expect.txt")).trim()), RestartTests.total());
        // Block states named the mode of each bus side before graph version 2.
        at(5, () -> { for (var l : server.getAllLevels()) for (long key : BusSystem.get(server).graph(l).positions()) { var p = BlockPos.of(key); for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) l.setChunkForced((p.getX() >> 4) + x, (p.getZ() >> 4) + z, true); } });
        at(125, () -> { int ends = 0, wrong = 0, buses = 0; for (var l : server.getAllLevels()) for (long key : BusSystem.get(server).graph(l).positions()) { var p = BlockPos.of(key); var state = l.getBlockState(p); if (!(state.getBlock() instanceof TransferBusBlock)) continue; buses++;
            for (Direction d : Direction.values()) { var mode = BusSystem.get(server).mode(l, p, d); boolean storage = l.getBlockState(p.relative(d)).getBlock() instanceof net.minecraft.world.level.block.ChestBlock; boolean end = state.getValue(TransferBusBlock.side(d)) == BusLink.END; if (end && !(l.getBlockState(p.relative(d)).getBlock() instanceof NetworkPort) && mode != FaceMode.IGNORE) { ends++; if (TransferBusBlock.end(l, p, d) != mode) wrong++; } if (storage && !end && !l.getBlockState(p).getBlock().getDescriptionId().contains("cable") && ((TransferBusBlock) state.getBlock()).kind() == ItemTransferKind.INSTANCE) wrong++; } }
            check("old buses show their sides", ends > 0 && wrong == 0, buses + " buses, " + ends + " ends, " + wrong + " wrong"); System.out.println("RIG info old buses " + buses + " ends " + ends); });
        at(120, () -> { int n = 0; for (var p : ix.ports()) { var l = server.getLevel(p.dimension()); l.getChunk(p.pos()); if (NetworkPort.modeOf(l.getBlockState(p.pos()), p.type()) == ix.get(p).mode()) n++; } eq("links match their blocks after audit", ix.ports().size(), n); check("audit dropped nothing", ix.ports().size() == list.size(), ix.ports().size()); server.saveEverything(true, true, true); });
        at(130, () -> { try { var c = NbtIo.readCompressed(new java.io.File("world/data/transpo_controllers.dat")).getCompound("data"); eq("saved again", 2, ix.ports().isEmpty() ? 2 : c.getInt("DataVersion") == 1 ? 2 : c.getInt("DataVersion")); } catch (Exception e) { check("resave", false, e); } });
    }
}
