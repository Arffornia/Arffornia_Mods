package fr.thegostsniperfr.arffornia.paths;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Stands for the website in GameTests and dev runs, with its first kits; a second pick is refused, as within 24 h. */
public final class InMemoryPathsClient implements PathsClient {
    private static final Map<String, List<KitItem>> FIRST_KITS = Map.of(
            "workshop", List.of(new KitItem("arffornia:wrench", 1), new KitItem("create:goggles", 1), new KitItem("create:cogwheel", 8), new KitItem("create:belt_connector", 4)),
            "arcane", List.of(new KitItem("ars_nouveau:worn_notebook", 1), new KitItem("minecraft:book", 1), new KitItem("ars_nouveau:blue_archwood_sapling", 2), new KitItem("minecraft:bone_meal", 16)),
            "grower", List.of(new KitItem("farmersdelight:flint_knife", 1), new KitItem("farmersdelight:tomato_seeds", 8), new KitItem("minecraft:beetroot_seeds", 8), new KitItem("minecraft:bone_meal", 32)),
            "frontier", List.of(new KitItem("minecraft:spyglass", 1), new KitItem("minecraft:map", 1), new KitItem("minecraft:oak_chest_boat", 1), new KitItem("minecraft:torch", 32)));

    private final Map<UUID, String> active = new ConcurrentHashMap<>();
    private final Set<UUID> unreachable = ConcurrentHashMap.newKeySet();

    /** The website no longer answers for this player. */
    public void goDownFor(UUID player) {
        unreachable.add(player);
    }

    @Override
    public CompletableFuture<Meeting> meet(UUID player) {
        return CompletableFuture.completedFuture(unreachable.contains(player) ? null : new Meeting(active.get(player), FIRST_KITS));
    }

    @Override
    public CompletableFuture<Choice> choose(UUID player, String path) {
        if (unreachable.contains(player)) {
            return CompletableFuture.completedFuture(Choice.FAILED);
        }
        String known = active.putIfAbsent(player, path);
        return CompletableFuture.completedFuture(known == null || known.equals(path) ? Choice.CHOSEN : Choice.TOO_SOON);
    }
}
