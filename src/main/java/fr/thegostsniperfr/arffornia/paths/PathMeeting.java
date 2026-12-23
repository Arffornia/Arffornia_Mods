package fr.thegostsniperfr.arffornia.paths;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Status;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The meeting: four ways to play, shown to a player who has none, who leaves it with a path, its kit and a first goal.
 * The website keeps the choice and gives the kit as a pending reward. Call on the server thread.
 */
public final class PathMeeting {
    private static final Map<UUID, String> KNOWN = new ConcurrentHashMap<>();
    private static volatile PathsClient client;

    private PathMeeting() {
    }

    public static synchronized PathsClient client() {
        if (client == null) {
            client = ProgressionBackends.isFake() ? new InMemoryPathsClient()
                    : new HttpPathsClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        }
        return client;
    }

    /** The path the player is on; empty before the first pick, or before the website said it. */
    public static Optional<PlayerPath> known(ServerPlayer player) {
        return Optional.ofNullable(KNOWN.get(player.getUUID())).flatMap(PlayerPath::of);
    }

    /** Reads the player's path without showing anything; done when {@link #known} is up to date. */
    public static CompletableFuture<Void> refresh(ServerPlayer player) {
        return client().meet(player.getUUID()).thenAcceptAsync(meeting -> remember(player, meeting), player.server);
    }

    private static void remember(ServerPlayer player, PathsClient.Meeting meeting) {
        if (meeting != null && meeting.active() != null && !player.hasDisconnected()) {
            KNOWN.put(player.getUUID(), meeting.active());
        }
    }

    public static void forget(UUID player) {
        KNOWN.remove(player);
    }

    /** Opens the four paths; a website that does not answer is said on the same screen. */
    public static void open(ServerPlayer player) {
        client().meet(player.getUUID()).thenAcceptAsync(meeting -> {
            remember(player, meeting);
            show(player, meeting, meeting == null ? Status.UNAVAILABLE : Status.OPEN);
        }, player.server);
    }

    /** After the tour: only a player without a path meets them, and a silent website never interrupts anyone. */
    public static void openIfNone(ServerPlayer player) {
        client().meet(player.getUUID()).thenAcceptAsync(meeting -> {
            remember(player, meeting);
            if (meeting != null && meeting.active() == null) {
                show(player, meeting, Status.OPEN);
            }
        }, player.server);
    }

    public static void choose(ServerPlayer player, String key) {
        Optional<PlayerPath> path = PlayerPath.of(key);
        if (path.isEmpty()) {
            return;
        }
        PathsClient paths = client();
        paths.choose(player.getUUID(), key).thenCompose(choice -> paths.meet(player.getUUID()).thenAcceptAsync(meeting -> {
            if (choice == PathsClient.Choice.CHOSEN) {
                KNOWN.put(player.getUUID(), key);
            } else {
                remember(player, meeting);
            }
            show(player, meeting, switch (choice) {
                case CHOSEN -> Status.CHOSEN;
                case TOO_SOON -> Status.TOO_SOON;
                case FAILED -> Status.UNAVAILABLE;
            });
        }, player.server));
    }

    private static void show(ServerPlayer player, PathsClient.Meeting meeting, Status status) {
        if (player.hasDisconnected()) {
            return;
        }
        Map<String, List<PathsClient.KitItem>> kits = meeting == null ? Map.of() : meeting.firstKits();
        List<ClientboundPathsPacket.Offer> offers = Arrays.stream(PlayerPath.values())
                .map(path -> new ClientboundPathsPacket.Offer(path.key(), stacks(kits.getOrDefault(path.key(), List.of())))).toList();
        TutorialUi.sendTo(player, new ClientboundPathsPacket(status, known(player).map(PlayerPath::key).orElse(""), offers));
    }

    private static List<ItemStack> stacks(List<PathsClient.KitItem> kit) {
        return kit.stream().map(entry -> {
            ResourceLocation id = ResourceLocation.tryParse(entry.item());
            return id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id)
                    .map(item -> new ItemStack(item, Math.clamp(entry.count(), 1, item.getDefaultMaxStackSize()))).orElse(ItemStack.EMPTY);
        }).filter(stack -> !stack.isEmpty()).toList();
    }
}
