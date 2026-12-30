package fr.thegostsniperfr.arffornia.paths;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket.Status;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The meeting: four ways to play, shown to a player who has none, who leaves it with a path, its kit and a first goal.
 * The website keeps the choice and gives the kit as a pending reward. Call on the server thread.
 */
public final class PathMeeting {
    private static final Map<UUID, CompletableFuture<PathsClient.Meeting>> ASKING = new ConcurrentHashMap<>();
    private static final Set<UUID> CHOOSING = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Answer> LAST = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> CHOSE_AT = new ConcurrentHashMap<>();
    /** How long an answer serves again, and how long a player waits between two choices. */
    private static final long REST_MS = 5000;
    /** Past this, the paths open with what the game remembers instead of leaving the click without an answer. */
    private static final int PATIENCE_TICKS = 20 * 2;
    /** Who asked for the paths and still sees nothing, with the tick their patience ends. */
    private static final Map<UUID, Integer> WAITING = new HashMap<>();
    private static volatile PathsClient client;

    private record Answer(PathsClient.Meeting meeting, long at) {
    }

    private PathMeeting() {
    }

    public static synchronized PathsClient client() {
        if (client == null) {
            client = ProgressionBackends.isFake() ? new InMemoryPathsClient()
                    : new HttpPathsClient(ArfforniaApiService.getInstance().http(), Arffornia.LOGGER);
        }
        return client;
    }

    /** The path the player is on, as the website last said; empty before the first pick. */
    public static Optional<PlayerPath> known(ServerPlayer player) {
        return player.getData(ModAttachments.PATHS).active().flatMap(PlayerPath::of);
    }

    /** The website said something that contradicts the last answer: ask again. */
    static void refreshNow(ServerPlayer player) {
        LAST.remove(player.getUUID());
        ASKING.remove(player.getUUID());
        meet(player, (online, meeting) -> {
        });
    }

    /** Reads the player's path without showing anything; {@code found} runs when the website knows one. */
    public static void refresh(ServerPlayer player, Runnable found) {
        meet(player, (online, meeting) -> known(online).ifPresent(path -> found.run()));
    }

    /** One question to the website at a time per player, whose answer serves every request made meanwhile. */
    private static void meet(ServerPlayer player, BiConsumer<ServerPlayer, PathsClient.Meeting> then) {
        UUID id = player.getUUID();
        Answer last = LAST.get(id);
        if (last != null && Util.getMillis() - last.at() < REST_MS) {
            then.accept(player, last.meeting());
            return;
        }
        boolean choosing = CHOOSING.contains(id);
        Long choseAt = CHOSE_AT.get(id);
        PathState known = player.getData(ModAttachments.PATHS);
        CompletableFuture<PathsClient.Meeting> asked = ASKING.computeIfAbsent(id, client()::meet);
        asked.whenComplete((meeting, error) -> ASKING.remove(id, asked));
        asked.whenCompleteAsync((meeting, error) -> {
            // An answer from before a choice would put the player back on their old path.
            boolean outdated = choosing || !Objects.equals(choseAt, CHOSE_AT.get(id));
            // Not the entity that asked: a respawn meanwhile replaced it.
            ServerPlayer online = player.server.getPlayerList().getPlayer(id);
            if (online == null || outdated) {
                return;
            }
            LAST.put(id, new Answer(meeting, Util.getMillis()));
            // A report answered meanwhile knows more than this read, which may be older.
            if (meeting != null && known.equals(online.getData(ModAttachments.PATHS))) {
                Quests.accept(online, meeting.state());
            }
            then.accept(online, meeting);
        }, player.server);
    }

    public static void forget(UUID player) {
        LAST.remove(player);
        CHOSE_AT.remove(player);
        WAITING.remove(player);
    }

    /** Opens the four paths; a website that does not answer is said on the same screen. */
    public static void open(ServerPlayer player) {
        WAITING.put(player.getUUID(), player.server.getTickCount() + PATIENCE_TICKS);
        meet(player, (online, meeting) -> {
            if (WAITING.remove(online.getUUID()) != null) {
                show(online, meeting, meeting == null ? Status.UNAVAILABLE : Status.OPEN);
            }
        });
    }

    static void tick(MinecraftServer server) {
        WAITING.entrySet().removeIf(waiting -> {
            boolean isOver = server.getTickCount() >= waiting.getValue();
            ServerPlayer online = isOver ? server.getPlayerList().getPlayer(waiting.getKey()) : null;
            if (online != null && !CHOOSING.contains(online.getUUID())) {
                show(online, null, Status.UNAVAILABLE);
            }
            return isOver;
        });
    }

    /** After the tour: only a player without a path meets them. {@code otherwise} is for who has one, or when the website is silent. */
    public static void openIfNone(ServerPlayer player, Consumer<ServerPlayer> otherwise) {
        meet(player, (online, meeting) -> {
            if (meeting != null && meeting.state().active().isEmpty()) {
                show(online, meeting, Status.OPEN);
            } else {
                otherwise.accept(online);
            }
        });
    }

    public static void choose(ServerPlayer player, String key) {
        if (PlayerPath.of(key).isEmpty()) {
            return;
        }
        Long before = CHOSE_AT.get(player.getUUID());
        if (before != null && Util.getMillis() - before < REST_MS) {
            meet(player, (online, meeting) -> show(online, meeting, Status.UNAVAILABLE));
            return;
        }
        if (!CHOOSING.add(player.getUUID())) {
            return;
        }
        CHOSE_AT.put(player.getUUID(), Util.getMillis());
        WAITING.remove(player.getUUID());
        // The website refuses a quest of a path the player left: what they finished on this one goes first.
        Quests.flush(player.server, player.getUUID()).thenCompose(sent -> client().choose(player.getUUID(), key)).whenCompleteAsync((choice, error) -> {
            CHOOSING.remove(player.getUUID());
            ASKING.remove(player.getUUID());
            LAST.remove(player.getUUID());
            ServerPlayer online = player.server.getPlayerList().getPlayer(player.getUUID());
            if (online == null) {
                return;
            }
            boolean started = online.getData(ModAttachments.PATHS).standings().containsKey(key);
            if (choice == PathsClient.Choice.CHOSEN) {
                Quests.accept(online, online.getData(ModAttachments.PATHS).withActive(key));
            }
            Status answer = choice == PathsClient.Choice.CHOSEN ? started ? Status.RETURNED : Status.CHOSEN
                    : choice == PathsClient.Choice.TOO_SOON ? Status.TOO_SOON : Status.UNAVAILABLE;
            meet(online, (now, meeting) -> show(now, meeting, answer));
        }, player.server);
    }

    private static void show(ServerPlayer player, PathsClient.Meeting meeting, Status status) {
        Map<String, PathsClient.Offer> offers = meeting == null ? Map.of() : meeting.offers();
        List<ClientboundPathsPacket.Offer> shown = Arrays.stream(PlayerPath.values()).map(path -> {
            PathsClient.Offer offer = offers.getOrDefault(path.key(), PathsClient.Offer.NONE);
            return new ClientboundPathsPacket.Offer(path.key(), player.getData(ModAttachments.PATHS).standings().containsKey(path.key()), stacks(offer.kit()), offer.levelNames().stream().<Component>map(PathTitles::text).toList());
        }).toList();
        String active = known(player).map(PlayerPath::key).orElse("");
        Optional<ClientboundPathsPacket.Standing> standing = active.isEmpty() ? Optional.empty() : Optional.of(Quests.standing(player, active));
        TutorialUi.sendTo(player, new ClientboundPathsPacket(status, active, shown, standing));
    }

    private static List<ItemStack> stacks(List<PathsClient.KitItem> kit) {
        return kit.stream().map(entry -> {
            ResourceLocation id = ResourceLocation.tryParse(entry.item());
            return id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id)
                    .map(item -> new ItemStack(item, Math.clamp(entry.count(), 1, item.getDefaultMaxStackSize()))).orElse(ItemStack.EMPTY);
        }).filter(stack -> !stack.isEmpty()).toList();
    }
}
