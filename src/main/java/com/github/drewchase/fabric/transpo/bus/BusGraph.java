package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.SavedItems;
import com.github.drewchase.fabric.transpo.compat.ModSavedData;
import com.github.drewchase.fabric.transpo.transfer.Access;
import com.github.drewchase.fabric.transpo.transfer.TransferOrder;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class BusGraph extends ModSavedData {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int FACES = 0xFFF;
    private static final int TIER_SHIFT = 12;
    private static final int CONTROLLER = 1 << 14;
    /** The third bit of the tier. Older worlds never set it, because there were only four tiers. */
    private static final int HIGH_TIER = 1 << 15;
    private static final int ENDS = FACES | CONTROLLER;
    private static final int TYPE_SHIFT = 16;
    private static final int PRESENT = 1 << 24;
    private static final int ORDER_SHIFT = 25;
    private static final int CONNECTION = PRESENT | 0xFF << TYPE_SHIFT;

    private final Long2IntOpenHashMap nodes = new Long2IntOpenHashMap();
    private final Long2IntOpenHashMap lineIds = new Long2IntOpenHashMap();
    private final Int2ObjectOpenHashMap<Line> lines = new Int2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Access> access = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<BusFilter> filters = new Long2ObjectOpenHashMap<>();
    private Consumer<Line> listener = line -> {
    };
    /** Buses from before version 2, whose block states named each side's mode. Their looks are set again once loaded. */
    private final LongOpenHashSet outdated = new LongOpenHashSet();
    private int nextLine = 1;
    private int revision;

    private static int bits(BusTier tier) {
        return (tier.ordinal() & 3) << TIER_SHIFT | (tier.ordinal() > 3 ? HIGH_TIER : 0);
    }

    public static int tier(int node) {
        return node >> TIER_SHIFT & 3 | ((node & HIGH_TIER) == 0 ? 0 : 4);
    }

    public static TransferType type(int node) {
        return TransferType.values()[node >> TYPE_SHIFT & 0xFF];
    }

    public static FaceMode mode(int node, Direction direction) {
        return FaceMode.values()[node >> direction.get3DDataValue() * 2 & 3];
    }

    public static TransferOrder order(int node) {
        return TransferOrder.values()[node >> ORDER_SHIFT & 3];
    }

    public @Nullable Access access(long pos) {
        return access.get(pos);
    }

    public @Nullable BusFilter filter(long pos) {
        return filters.isEmpty() ? null : filters.get(pos);
    }

    public @Nullable BusFilter setFilter(long pos, @Nullable BusFilter filter) {
        setDirty();
        return filter == null ? filters.remove(pos) : filters.put(pos, filter);
    }

    public void setAccess(long pos, Access value) {
        access.put(pos, value);
        setDirty();
    }

    public void setLineAccess(long start, Access value, Predicate<@Nullable Access> editable) {
        walk(start, (pos, node) -> {
            if (editable.test(access.get(pos))) access.put(pos, value);
            return true;
        });
        setDirty();
    }

    public LongList convertible(long start, BusTier tier, int limit) {
        boolean upgrade = tier.ordinal() > tier(nodes.get(start));
        LongArrayList found = new LongArrayList();
        walk(start, (pos, node) -> {
            if (upgrade ? tier(node) < tier.ordinal() : tier(node) > tier.ordinal()) found.add(pos);
            return found.size() < limit;
        });
        return found;
    }

    private void walk(long start, Visitor visitor) {
        LongOpenHashSet visited = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        if (nodes.get(start) == 0) return;
        visited.add(start);
        queue.enqueue(start);
        while (!queue.isEmpty()) {
            long pos = queue.dequeueLong();
            int node = nodes.get(pos);
            if (!visitor.visit(pos, node)) return;
            for (Direction direction : DIRECTIONS) {
                long next = relative(pos, direction);
                if (connects(node, nodes.get(next)) && visited.add(next)) queue.enqueue(next);
            }
        }
    }

    public void setTier(long pos, BusTier tier) {
        int node = nodes.get(pos);
        if (node == 0) return;
        Line line = lineAt(pos);
        line.remove(pos, node);
        node = node & ~(3 << TIER_SHIFT | HIGH_TIER) | bits(tier);
        nodes.put(pos, node);
        line.add(pos, node);
        setDirty();
    }

    public static boolean touchesController(int node) {
        return (node & CONTROLLER) != 0;
    }

    private static boolean connects(int node, int other) {
        return ((node ^ other) & CONNECTION) == 0;
    }

    public static long relative(long pos, Direction direction) {
        return BlockPos.offset(pos, direction);
    }

    public void setListener(Consumer<Line> listener) {
        this.listener = listener;
    }

    public int node(long pos) {
        return nodes.get(pos);
    }

    public @Nullable Line lineAt(long pos) {
        return lines.get(lineIds.get(pos));
    }

    public @Nullable Line line(int id) {
        return lines.get(id);
    }

    public int lineCount() {
        return lines.size();
    }

    public int revision() {
        return revision;
    }

    /** Buses that still show the look of an older mod version. */
    LongOpenHashSet outdated() {
        return outdated;
    }

    public long[] positions() {
        return nodes.keySet().toLongArray();
    }

    public void changed(Line line) {
        revision++;
        setDirty();
        listener.accept(line);
    }

    public void place(long pos, TransferType type, BusTier tier, boolean controller) {
        int node = PRESENT | type.ordinal() << TYPE_SHIFT | bits(tier) | (controller ? CONTROLLER : 0);
        Line line = null;
        int neighbours = 0;
        boolean merged = false;
        for (Direction direction : DIRECTIONS) {
            long next = relative(pos, direction);
            if (!connects(node, nodes.get(next))) continue;
            neighbours++;
            Line other = lineAt(next);
            if (line == null) {
                line = other;
                insert(pos, node, line);
            } else if (line != other) {
                merged = true;
                changed(line);
                changed(other);
                if (line.size >= other.size) {
                    relabel(next, other, line);
                } else {
                    relabel(pos, line, other);
                    line = other;
                }
            }
        }
        if (line == null) {
            line = newLine();
            insert(pos, node, line);
        }
        setDirty();
        if (merged || controller || neighbours > 1) changed(line);
    }

    public Long2IntOpenHashMap steps(LongList starts, TransferType type, int minTier) {
        Long2IntOpenHashMap ends = new Long2IntOpenHashMap();
        LongOpenHashSet visited = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        Set<Line> reached = new ReferenceOpenHashSet<>();
        int remaining = 0;
        for (long start : starts) {
            int node = nodes.get(start);
            if (node == 0 || type(node) != type || tier(node) < minTier || !visited.add(start)) continue;
            queue.enqueue(start);
            Line line = lineAt(start);
            if (reached.add(line)) remaining += line.ends.size();
        }
        for (int step = 1; remaining > 0 && !queue.isEmpty(); step++) {
            for (int i = queue.size(); i > 0; i--) {
                long pos = queue.dequeueLong();
                int node = nodes.get(pos);
                if ((node & ENDS) != 0) {
                    ends.put(pos, step);
                    remaining--;
                }
                for (Direction direction : DIRECTIONS) {
                    long next = relative(pos, direction);
                    int other = nodes.get(next);
                    if (connects(node, other) && tier(other) >= minTier && visited.add(next)) queue.enqueue(next);
                }
            }
        }
        return ends;
    }

    private void insert(long pos, int node, Line line) {
        nodes.put(pos, node);
        lineIds.put(pos, line.id);
        line.add(pos, node);
    }

    public void remove(long pos) {
        int node = nodes.remove(pos);
        if (node == 0) return;
        access.remove(pos);
        filters.remove(pos);
        Line line = lines.get(lineIds.remove(pos));
        line.remove(pos, node);
        long[] neighbours = new long[DIRECTIONS.length];
        int count = 0;
        for (Direction direction : DIRECTIONS) {
            long next = relative(pos, direction);
            if (connects(node, nodes.get(next))) neighbours[count++] = next;
        }
        setDirty();
        if ((node & ENDS) != 0 || count > 1) changed(line);
        if (count == 0) {
            lines.remove(line.id);
        } else if (count > 1) {
            split(line, neighbours, count);
        }
    }

    public FaceMode setMode(long pos, Direction direction, FaceMode mode) {
        int node = nodes.get(pos);
        FaceMode previous = mode(node, direction);
        int shift = direction.get3DDataValue() * 2;
        update(pos, node, node & ~(3 << shift) | mode.ordinal() << shift);
        return previous;
    }

    public void setOrder(long pos, TransferOrder order) {
        int node = nodes.get(pos);
        update(pos, node, node & ~(3 << ORDER_SHIFT) | order.ordinal() << ORDER_SHIFT);
    }

    public void setController(long pos, boolean controller) {
        int node = nodes.get(pos);
        if (node != 0) update(pos, node, controller ? node | CONTROLLER : node & ~CONTROLLER);
    }

    private void update(long pos, int old, int node) {
        if (old == 0 || old == node) return;
        nodes.put(pos, node);
        Line line = lineAt(pos);
        if ((node & ENDS) != 0) line.ends.add(pos);
        else line.ends.remove(pos);
        setDirty();
    }

    private Line newLine() {
        Line line = new Line(nextLine++);
        lines.put(line.id, line);
        return line;
    }

    private void move(long pos, Line from, Line into) {
        int node = nodes.get(pos);
        lineIds.put(pos, into.id);
        from.remove(pos, node);
        into.add(pos, node);
    }

    private void relabel(long start, Line from, Line into) {
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        move(start, from, into);
        queue.enqueue(start);
        while (!queue.isEmpty()) {
            long pos = queue.dequeueLong();
            for (Direction direction : DIRECTIONS) {
                long next = relative(pos, direction);
                if (lineIds.get(next) != from.id) continue;
                move(next, from, into);
                queue.enqueue(next);
            }
        }
        lines.remove(from.id);
    }

    private void split(Line line, long[] starts, int count) {
        Long2ByteOpenHashMap owners = new Long2ByteOpenHashMap();
        owners.defaultReturnValue((byte) -1);
        LongArrayFIFOQueue[] queues = new LongArrayFIFOQueue[count];
        int[] group = new int[count];
        for (int i = 0; i < count; i++) {
            queues[i] = new LongArrayFIFOQueue();
            queues[i].enqueue(starts[i]);
            owners.put(starts[i], (byte) i);
            group[i] = i;
        }
        int groups = count;
        while (groups > 1) {
            for (int i = 0; i < count && groups > 1; i++) {
                if (group[i] < 0) continue;
                if (!queues[i].isEmpty()) {
                    long pos = queues[i].dequeueLong();
                    for (Direction direction : DIRECTIONS) {
                        long next = relative(pos, direction);
                        if (lineIds.get(next) != line.id) continue;
                        int owner = owners.get(next);
                        if (owner < 0) {
                            owners.put(next, (byte) i);
                            queues[i].enqueue(next);
                        } else if (group[owner] != group[i]) {
                            int joined = group[owner];
                            for (int j = 0; j < count; j++) if (group[j] == joined) group[j] = group[i];
                            groups--;
                        }
                    }
                } else if (exhausted(queues, group, group[i])) {
                    detach(line, owners, group, group[i]);
                    groups--;
                }
            }
        }
    }

    private static boolean exhausted(LongArrayFIFOQueue[] queues, int[] group, int id) {
        for (int i = 0; i < group.length; i++) if (group[i] == id && !queues[i].isEmpty()) return false;
        return true;
    }

    private void detach(Line line, Long2ByteOpenHashMap owners, int[] group, int id) {
        Line detached = newLine();
        for (Long2ByteMap.Entry entry : owners.long2ByteEntrySet()) {
            if (group[entry.getByteValue()] == id) move(entry.getLongKey(), line, detached);
        }
        for (int i = 0; i < group.length; i++) if (group[i] == id) group[i] = -1 - i;
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag) {
        long[] positions = new long[nodes.size()];
        int[] data = new int[positions.length];
        int[] ids = new int[positions.length];
        int[] owners = new int[positions.length];
        Object2IntLinkedOpenHashMap<Access> table = new Object2IntLinkedOpenHashMap<>();
        table.defaultReturnValue(-1);
        ListTag accessList = new ListTag();
        int i = 0;
        for (Long2IntMap.Entry entry : nodes.long2IntEntrySet()) {
            positions[i] = entry.getLongKey();
            data[i] = entry.getIntValue();
            Access owner = access.get(entry.getLongKey());
            int index = owner == null ? -1 : table.getInt(owner);
            if (owner != null && index < 0) {
                index = accessList.size();
                table.put(owner, index);
                accessList.add(owner.save());
            }
            owners[i] = index;
            ids[i++] = lineIds.get(entry.getLongKey());
        }
        ListTag filterList = new ListTag();
        filters.forEach((pos, filter) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", pos);
            entry.put("mesh", SavedItems.save(filter.mesh()));
            filterList.add(entry);
        });
        tag.put("access", accessList);
        tag.putIntArray("owners", owners);
        tag.put("filters", filterList);
        ListTag types = new ListTag();
        for (TransferType type : TransferType.values()) types.add(StringTag.valueOf(type.id()));
        tag.putInt("DataVersion", 2);
        if (!outdated.isEmpty()) tag.putLongArray("outdated", outdated.toLongArray());
        tag.put("types", types);
        tag.putLongArray("positions", positions);
        tag.putIntArray("nodes", data);
        tag.putIntArray("lines", ids);
        tag.putInt("nextLine", nextLine);
        tag.putInt("revision", revision);
        return tag;
    }

    public static BusGraph load(CompoundTag tag) {
        BusGraph graph = new BusGraph();
        ListTag types = tag.getList("types", Tag.TAG_STRING);
        long[] positions = tag.getLongArray("positions");
        int[] data = tag.getIntArray("nodes");
        int[] ids = tag.getIntArray("lines");
        int[] owners = tag.getIntArray("owners");
        List<Access> table = new ArrayList<>();
        for (Tag element : tag.getList("access", Tag.TAG_COMPOUND)) table.add(Access.load((CompoundTag) element));
        for (Tag element : tag.getList("filters", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            ItemStack mesh = SavedItems.load(entry.getCompound("mesh"));
            if (!mesh.isEmpty()) graph.filters.put(entry.getLong("pos"), new BusFilter(mesh));
        }
        for (int i = 0; i < positions.length; i++) {
            Access owner = i < owners.length && owners[i] >= 0 && owners[i] < table.size() ? table.get(owners[i]) : null;
            if (owner != null) graph.access.put(positions[i], owner);
            int type = TransferType.fromId(types.getString(data[i] >> TYPE_SHIFT & 0xFF)).ordinal();
            int node = data[i] & ~(0xFF << TYPE_SHIFT | CONTROLLER) | type << TYPE_SHIFT;
            graph.nodes.put(positions[i], node);
            graph.lineIds.put(positions[i], ids[i]);
            graph.lines.computeIfAbsent(ids[i], Line::new).add(positions[i], node);
        }
        for (long pos : tag.getInt("DataVersion") < 2 ? positions : tag.getLongArray("outdated")) graph.outdated.add(pos);
        graph.nextLine = Math.max(1, tag.getInt("nextLine"));
        graph.revision = tag.getInt("revision");
        return graph;
    }

    private interface Visitor {
        boolean visit(long pos, int node);
    }

    public static final class Line {
        final int id;
        final LongOpenHashSet ends = new LongOpenHashSet();
        final Set<BusRouter.Plan> plans = new ReferenceOpenHashSet<>();
        private final int[] tiers = new int[BusTier.values().length];
        private int size;

        private Line(int id) {
            this.id = id;
        }

        public int size() {
            return size;
        }

        public int count(int fromTier, int toTier) {
            int count = 0;
            for (int tier = fromTier; tier < toTier; tier++) count += tiers[tier];
            return count;
        }

        public boolean uniform() {
            for (int count : tiers) if (count == size) return true;
            return false;
        }

        private void add(long pos, int node) {
            size++;
            tiers[tier(node)]++;
            if ((node & ENDS) != 0) ends.add(pos);
        }

        private void remove(long pos, int node) {
            size--;
            tiers[tier(node)]--;
            ends.remove(pos);
        }
    }
}
