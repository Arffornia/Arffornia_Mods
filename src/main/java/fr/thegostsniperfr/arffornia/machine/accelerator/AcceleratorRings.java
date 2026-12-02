package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.machine.LineOfSight;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Every accelerator ring of a level, saved with the level, so a ring is known while its Injector is unloaded (spec 022,
 * research rules R4 and R5): which ring each pylon belongs to (a pylon joins one ring), and which cells each linked
 * segment crosses. A block change on a segment's line, or a pylon broken, reaches the Injector at once when it is
 * loaded, and otherwise waits here as a notice it reads when it loads. No chunk is ever loaded for this.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class AcceleratorRings extends SavedData {
    private static final String NAME = Arffornia.MODID + "_accelerator_rings";
    private static final Factory<AcceleratorRings> FACTORY = new Factory<>(AcceleratorRings::new, AcceleratorRings::load, null);

    /** What changed on a ring while its Injector was unloaded. */
    public record Notices(Set<Integer> dirtySegments, Set<BlockPos> removedPylons) {
    }

    private static final class Ring {
        private final List<BlockPos> nodes;
        private final boolean[] linked;
        private final Set<Integer> dirty = new TreeSet<>();
        private final Set<BlockPos> removed = new HashSet<>();

        private Ring(List<BlockPos> nodes, boolean[] linked) {
            this.nodes = List.copyOf(nodes);
            this.linked = linked.clone();
        }
    }

    private final Map<BlockPos, Ring> rings = new HashMap<>();
    private final Long2ObjectMap<BlockPos> pylonOwners = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<Set<BlockPos>> ringsByChunk = new Long2ObjectOpenHashMap<>();
    private final Map<BlockPos, Long2IntMap> segmentCells = new HashMap<>();
    private final Set<BlockPos> loadedPylons = new LinkedHashSet<>();

    public static AcceleratorRings get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /**
     * Records the ring of the Injector whose beam starts at {@code nodes[0]}: its nodes in order and which segments
     * are linked, segment {@code i} running from node {@code i} to node {@code i + 1}.
     */
    void put(BlockPos injector, List<BlockPos> nodes, boolean[] linked) {
        Ring previous = rings.get(injector);
        unindex(injector);
        Ring ring = new Ring(nodes, linked);
        if (previous != null) {
            ring.dirty.addAll(previous.dirty);
            ring.removed.addAll(previous.removed);
        }
        rings.put(injector.immutable(), ring);
        index(injector, ring);
        setDirty();
    }

    void remove(BlockPos injector) {
        unindex(injector);
        if (rings.remove(injector) != null) {
            setDirty();
        }
    }

    public boolean has(BlockPos injector) {
        return rings.containsKey(injector);
    }

    /** The Injector whose ring {@code pylon} belongs to, whether that Injector is loaded or not. */
    public Optional<BlockPos> ownerOf(BlockPos pylon) {
        return Optional.ofNullable(pylonOwners.get(pylon.asLong()));
    }

    Notices take(BlockPos injector) {
        Ring ring = rings.get(injector);
        if (ring == null || ring.dirty.isEmpty() && ring.removed.isEmpty()) {
            return new Notices(Set.of(), Set.of());
        }
        Notices notices = new Notices(Set.copyOf(ring.dirty), Set.copyOf(ring.removed));
        ring.dirty.clear();
        ring.removed.clear();
        setDirty();
        return notices;
    }

    /** A block changed at {@code pos}: the segment whose line crosses it, if any, is checked again. */
    public void blockChanged(ServerLevel level, BlockPos pos) {
        Set<BlockPos> candidates = ringsByChunk.get(ChunkPos.asLong(pos));
        if (candidates == null) {
            return;
        }
        for (BlockPos injector : List.copyOf(candidates)) {
            int segment = segmentCells.get(injector).getOrDefault(pos.asLong(), -1);
            if (segment < 0) {
                continue;
            }
            if (level.isLoaded(injector) && level.getBlockEntity(injector) instanceof InjectorBlockEntity entity) {
                entity.segmentChanged(segment);
            } else if (rings.get(injector).dirty.add(segment)) {
                setDirty();
            }
        }
    }

    void pylonRemoved(ServerLevel level, BlockPos pylon) {
        BlockPos injector = pylonOwners.get(pylon.asLong());
        if (injector == null) {
            return;
        }
        if (level.isLoaded(injector) && level.getBlockEntity(injector) instanceof InjectorBlockEntity entity) {
            entity.pylonRemoved(pylon);
        } else if (rings.get(injector).removed.add(pylon.immutable())) {
            setDirty();
        }
    }

    void pylonLoaded(BlockPos pylon) {
        loadedPylons.add(pylon.immutable());
    }

    /**
     * Pylons that loaded this tick compare their ring with the index: one whose ring is gone, or no longer lists it,
     * leaves it; one that saw an older generation has its segments checked again.
     */
    private void settleLoadedPylons(ServerLevel level) {
        List<BlockPos> pending = new ArrayList<>(loadedPylons);
        loadedPylons.clear();
        for (BlockPos pos : pending) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof PylonBlockEntity pylon) || pylon.injector().isEmpty()) {
                continue;
            }
            BlockPos claimed = pylon.injector().get();
            if (!claimed.equals(pylonOwners.get(pos.asLong()))) {
                pylon.leaveRing();
                continue;
            }
            if (level.isLoaded(claimed) && level.getBlockEntity(claimed) instanceof InjectorBlockEntity injector) {
                injector.pylonLoaded(pylon);
            }
        }
    }

    private void index(BlockPos injector, Ring ring) {
        Long2IntMap cells = new Long2IntOpenHashMap();
        for (int i = 1; i < ring.nodes.size(); i++) {
            pylonOwners.put(ring.nodes.get(i).asLong(), injector.immutable());
        }
        for (int i = 0; i < ring.linked.length; i++) {
            if (!ring.linked[i]) {
                continue;
            }
            int segment = i;
            LineOfSight.forEachCell(ring.nodes.get(i), ring.nodes.get((i + 1) % ring.nodes.size()), cell -> cells.put(cell.asLong(), segment));
        }
        segmentCells.put(injector.immutable(), cells);
        for (long cell : cells.keySet()) {
            ringsByChunk.computeIfAbsent(ChunkPos.asLong(BlockPos.of(cell)), key -> new HashSet<>()).add(injector.immutable());
        }
    }

    private void unindex(BlockPos injector) {
        Ring ring = rings.get(injector);
        if (ring != null) {
            for (int i = 1; i < ring.nodes.size(); i++) {
                pylonOwners.remove(ring.nodes.get(i).asLong(), injector);
            }
        }
        Long2IntMap cells = segmentCells.remove(injector);
        if (cells != null) {
            for (long cell : cells.keySet()) {
                long chunk = ChunkPos.asLong(BlockPos.of(cell));
                Set<BlockPos> owners = ringsByChunk.get(chunk);
                if (owners != null && owners.remove(injector) && owners.isEmpty()) {
                    ringsByChunk.remove(chunk);
                }
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        rings.forEach((injector, ring) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("injector", injector.asLong());
            entry.putLongArray("nodes", ring.nodes.stream().mapToLong(BlockPos::asLong).toArray());
            byte[] linked = new byte[ring.linked.length];
            for (int i = 0; i < linked.length; i++) {
                linked[i] = (byte) (ring.linked[i] ? 1 : 0);
            }
            entry.putByteArray("linked", linked);
            entry.putIntArray("dirty", ring.dirty.stream().mapToInt(Integer::intValue).toArray());
            entry.putLongArray("removed", ring.removed.stream().mapToLong(BlockPos::asLong).toArray());
            list.add(entry);
        });
        tag.put("rings", list);
        return tag;
    }

    private static AcceleratorRings load(CompoundTag tag, HolderLookup.Provider registries) {
        AcceleratorRings index = new AcceleratorRings();
        for (Tag element : tag.getList("rings", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            BlockPos injector = BlockPos.of(entry.getLong("injector"));
            List<BlockPos> nodes = new ArrayList<>();
            for (long node : entry.getLongArray("nodes")) {
                nodes.add(BlockPos.of(node));
            }
            byte[] bytes = entry.getByteArray("linked");
            boolean[] linked = new boolean[bytes.length];
            for (int i = 0; i < bytes.length; i++) {
                linked[i] = bytes[i] != 0;
            }
            Ring ring = new Ring(nodes, linked);
            for (int segment : entry.getIntArray("dirty")) {
                ring.dirty.add(segment);
            }
            for (long removed : entry.getLongArray("removed")) {
                ring.removed.add(BlockPos.of(removed));
            }
            index.rings.put(injector, ring);
            index.index(injector, ring);
        }
        return index;
    }

    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            get(level).blockChanged(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            AcceleratorRings rings = get(level);
            if (!rings.loadedPylons.isEmpty()) {
                rings.settleLoadedPylons(level);
            }
        }
    }
}
