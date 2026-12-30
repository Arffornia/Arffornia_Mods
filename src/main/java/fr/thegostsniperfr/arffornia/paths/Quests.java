package fr.thegostsniperfr.arffornia.paths;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.achievement.GoalEvaluator;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMasterBlock;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvents;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialStatus;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The quests of the paths (spec 027): the website publishes them and keeps the points, this follows the active path's
 * ones with the achievements' evaluation and reports each finished quest once. Call on the server thread.
 */
public final class Quests {
    private static final int FLUSH_TICKS = 20 * 20;
    private static final int CATCH_UP_TICKS = 20 * 5;
    private static final int REFRESH_TICKS = 20 * 60 * 5;
    private static final int SHOWN = 3;
    private static final List<String> BANDS = List.of("early", "mid", "late");
    private static final long MAX_AGE_MS = 14L * 24 * 3600 * 1000;

    private static QuestCatalogue catalogue = QuestCatalogue.EMPTY;
    private static Map<String, List<QuestDef>> byTrigger = Map.of();
    private static final Map<UUID, CompletableFuture<Void>> SENDING = new HashMap<>();
    private static Consumer<ServerPlayer> kitWaiting = player -> {
    };
    private static long ticks;

    /** The quests' subscription to the {@link TriggerBus}. */
    public static final TriggerBus.Listener LISTENER = new TriggerBus.Listener() {
        @Override
        public boolean listens(String trigger) {
            return "tutorial_completed".equals(trigger) || byTrigger.containsKey(trigger);
        }

        @Override
        public void on(ServerPlayer player, TriggerEvent event) {
            if ("tutorial_completed".equals(event.trigger()) && TutorialUi.NEW_PLAYER.toString().equals(event.args().get("tutorial"))) {
                tourDone(player);
            }
            fire(player, event);
        }
    };

    private Quests() {
    }

    static Path cacheFile() {
        return FMLPaths.GAMEDIR.get().resolve("arffornia").resolve("quests.json");
    }

    // ------------------------------------------------------------------ lifecycle

    static void start(MinecraftServer server) {
        ticks = 0;
        SENDING.clear();
        useCatalogue(ProgressionBackends.isFake() ? QuestCatalogue.EMPTY : QuestCatalogue.readCache(cacheFile()));
        Arffornia.LOGGER.info("Quests: catalogue {} with {} quests", catalogue.version(), catalogue.quests().size());
        refreshCatalogue(server);
    }

    /** What to do when the website queued a kit for a player. */
    public static void onKitWaiting(Consumer<ServerPlayer> announce) {
        kitWaiting = announce;
    }

    public static void useCatalogue(QuestCatalogue next) {
        byTrigger = next.byTrigger();
        catalogue = next;
    }

    public static QuestCatalogue catalogue() {
        return catalogue;
    }

    private static void refreshCatalogue(MinecraftServer server) {
        PathMeeting.client().quests(catalogue.version()).thenAcceptAsync(answer -> answer.map(PathsClient.QuestsAnswer::json).ifPresent(json -> {
            try {
                useCatalogue(QuestCatalogue.parse(json));
            } catch (RuntimeException e) {
                Arffornia.LOGGER.error("Quests: the website sent something else than a catalogue, keeping {}: {}", catalogue.version(), e.getMessage());
                return;
            }
            AchievementCatalogue.writeCache(cacheFile(), json);
            Arffornia.LOGGER.info("Quests: catalogue {} loaded with {} quests", catalogue.version(), catalogue.quests().size());
        }), server);
    }

    static void tick(MinecraftServer server) {
        ticks++;
        if (ticks % FLUSH_TICKS == 0) {
            QuestOutbox.get(server).senders().forEach(player -> flush(server, player));
        }
        if (ticks % CATCH_UP_TICKS == 0) {
            server.getPlayerList().getPlayers().forEach(Quests::catchUp);
        }
        if (ticks % REFRESH_TICKS == 0 && !ProgressionBackends.isFake()) {
            refreshCatalogue(server);
            // A path can also be picked on the website.
            server.getPlayerList().getPlayers().forEach(PathMeeting::refreshNow);
        }
    }

    /** Once the website knows the player: reads their path, and reports what a crash or an outage left unreported. */
    public static void onJoin(ServerPlayer loggedIn) {
        // A respawn during the login replaced the player the sync started with.
        ServerPlayer player = loggedIn.server.getPlayerList().getPlayer(loggedIn.getUUID());
        if (player == null) {
            return;
        }
        QuestOutbox outbox = QuestOutbox.get(player.server);
        if (outbox.takeReset(player.getUUID())) {
            clear(player);
        }
        PathState paths = player.getData(ModAttachments.PATHS);
        player.getData(ModAttachments.QUESTS).unlocked().forEach((level, at) -> {
            String quest = level.substring(0, level.lastIndexOf('#'));
            if (!paths.reported().contains(quest)) {
                outbox.add(player.getUUID(), quest, pathOf(quest), at);
            }
        });
        if (!paths.reported().contains(QuestOutbox.TOUR) && Tutorials.progress(player, TutorialUi.NEW_PLAYER).status() == TutorialStatus.COMPLETED) {
            outbox.add(player.getUUID(), QuestOutbox.TOUR, "", System.currentTimeMillis());
        }
        PathMeeting.refreshNow(player);
        flush(player.server, player.getUUID());
    }

    /** A quest retired since it was finished is no longer in the catalogue; its key still names its path. */
    private static String pathOf(String quest) {
        return catalogue.quests().stream().filter(def -> def.id().equals(quest)).map(QuestDef::path).findFirst()
                .orElseGet(() -> quest.substring(quest.indexOf(':') + 1, quest.indexOf('/')));
    }

    /** The website reset the player's paths: so does the game. */
    public static void forget(MinecraftServer server, UUID uuid) {
        QuestOutbox.get(server).forget(uuid);
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        if (online != null) {
            clear(online);
        } else {
            QuestOutbox.get(server).resetAtJoin(uuid);
        }
    }

    private static void clear(ServerPlayer player) {
        player.setData(ModAttachments.QUESTS, AchievementState.EMPTY);
        player.setData(ModAttachments.PATHS, PathState.EMPTY);
        player.refreshTabListName();
    }

    /** Takes the website's answer on a player's paths. */
    static void accept(ServerPlayer player, PathState answer) {
        PathState before = player.getData(ModAttachments.PATHS);
        PathState now = answer.withReported(before.reported());
        player.setData(ModAttachments.PATHS, now);
        now.active().ifPresent(path -> QuestOutbox.get(player.server).release(player.getUUID(), path));
        if (now.gainedLevelOver(before)) {
            kitWaiting.accept(player);
        }
        int titleBefore = now.active().map(before::levelOf).orElse(0);
        if (titleBefore > 0 && now.levelOf(now.active().get()) > titleBefore) {
            PathTitles.of(player).ifPresent(title -> toast(player, ClientboundAchievementToastPacket.Kind.LEVEL,
                    PlayerPath.of(now.active().get()).map(PlayerPath::icon).orElse(ItemStack.EMPTY), title, Component.empty()));
        }
        player.refreshTabListName();
        if (!now.active().equals(before.active())) {
            catchUp(player);
        }
    }

    // ------------------------------------------------------------------ following

    /** The quests of the player's path they can do now: conditions met, and something this pack has. */
    public static List<QuestDef> open(ServerPlayer player) {
        return followed(player).filter(quest -> isOpen(player, quest)).toList();
    }

    private static Stream<QuestDef> followed(ServerPlayer player) {
        AchievementState state = player.getData(ModAttachments.QUESTS);
        return player.getData(ModAttachments.PATHS).active().map(catalogue::of).orElse(List.of()).stream().filter(quest -> !state.has(quest.id(), QuestDef.DONE));
    }

    /**
     * The few quests worth showing: the most advanced first, then the easiest. Of several targets for the same thing, the nearest.
     * What the player can do now comes before what waits for a machine or a goal; one of those still takes the last place when
     * it belongs to an earlier band, or the player would only learn about it once everything else is done.
     */
    public static List<QuestDef> next(ServerPlayer player) {
        Map<Boolean, List<QuestDef>> byWaiting = followed(player).filter(quest -> isOpen(player, quest) || missing(player, quest).isPresent())
                .sorted(Comparator.comparingDouble((QuestDef quest) -> -(double) progress(player, quest) / quest.target())
                        .thenComparingInt(quest -> BANDS.indexOf(quest.band())).thenComparingLong(QuestDef::target))
                .collect(Collectors.partitioningBy(quest -> missing(player, quest).isPresent()));
        Set<JsonObject> kinds = new HashSet<>();
        List<QuestDef> next = new ArrayList<>(byWaiting.get(false).stream().filter(quest -> kinds.add(quest.whatToDo())).limit(SHOWN).toList());
        List<QuestDef> waiting = byWaiting.get(true).stream().filter(quest -> kinds.add(quest.whatToDo())).toList();
        if (next.size() == SHOWN && !waiting.isEmpty() && progress(player, next.getLast()) == 0
                && BANDS.indexOf(waiting.getFirst().band()) < BANDS.indexOf(next.getLast().band())) {
            next.removeLast();
        }
        waiting.stream().limit(SHOWN - next.size()).forEach(next::add);
        return List.copyOf(next);
    }

    /** What the player lacks to do this quest, when the game knows: a machine, or a goal of a stage already open. */
    public static Optional<Component> missing(ServerPlayer player, QuestDef quest) {
        if (isOpen(player, quest)) {
            return "machine_output".equals(quest.trigger()) && progress(player, quest) == 0 && !hasMachine(player)
                    ? Optional.of(Component.translatable("gui.arffornia.paths.missing.machine")) : Optional.empty();
        }
        ProgressionSnapshot progression = Progressions.find(player.server, Progressions.activeProgressionOf(player)).orElse(null);
        if (progression == null || !progression.isKeyedStateKnown() || !isInThisPack(player.server, quest)) {
            return Optional.empty();
        }
        Map<String, ProgressionModel.Rule> goals = ProgressionModels.current(player.server).milestones();
        Conditions.Context context = Tutorials.context(player);
        ProgressionModel.Rule first = null;
        for (JsonElement element : quest.conditions()) {
            JsonObject condition = element.getAsJsonObject();
            if (Conditions.holds(condition, quest.id(), context)) {
                continue;
            }
            boolean isGoal = condition.has("type") && "team_has".equals(condition.get("type").getAsString()) && condition.has("milestone");
            ProgressionModel.Rule goal = isGoal ? goals.get(condition.get("milestone").getAsString()) : null;
            if (goal == null || !progression.isStageOpen(goal.stage())) {
                return Optional.empty();
            }
            first = first == null ? goal : first;
        }
        return Optional.ofNullable(first).map(goal -> Component.translatable("gui.arffornia.paths.missing.goal", PathTitles.text(goal.title())));
    }

    /** Whether someone of the team who is here ever placed the controller of an Arffornia machine. */
    private static boolean hasMachine(ServerPlayer player) {
        long team = Progressions.activeProgressionOf(player);
        return player.server.getPlayerList().getPlayers().stream().filter(mate -> mate == player || team != ModAttachments.NO_PROGRESSION && Progressions.activeProgressionOf(mate) == team)
                .anyMatch(mate -> BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof ControllerBlock || block instanceof MultiblockMasterBlock)
                        .anyMatch(block -> mate.getStats().getValue(Stats.ITEM_USED.get(block.asItem())) > 0));
    }

    /** Where the player stands on {@code path}, their active one, for its screen. */
    static ClientboundPathsPacket.Standing standing(ServerPlayer player, String path, boolean kitWaits) {
        PathState paths = player.getData(ModAttachments.PATHS);
        PathState.Standing standing = paths.standings().getOrDefault(path, new PathState.Standing(0, 0, 0, Map.of()));
        long switchIn = Math.max(0, paths.nextSwitchAt() - System.currentTimeMillis()) / 1000;
        return new ClientboundPathsPacket.Standing(PathTitles.of(player).orElse(Component.empty()), standing.level(), standing.xp(), standing.nextLevelXp(),
                (int) Math.min(Integer.MAX_VALUE, switchIn), next(player).stream().map(quest -> new ClientboundPathsPacket.Quest(icon(player.server, quest),
                PathTitles.text(quest.name()), description(quest), (int) progress(player, quest), (int) Math.min(Integer.MAX_VALUE, quest.target()),
                new ClientboundPathsPacket.Gain(quest.xp(), quest.arffs()), missing(player, quest))).toList(), kitWaits);
    }

    /** The website cannot know the player's keys, and claiming land is nothing but keys: that quest is told by the mod. */
    static Component description(QuestDef quest) {
        return "claim_entered".equals(quest.trigger()) ? Component.translatable("gui.arffornia.paths.quest.claim") : PathTitles.text(quest.description());
    }

    /** The item that says what the quest is about. */
    public static ItemStack icon(MinecraftServer server, QuestDef quest) {
        ItemStack named = named(server, quest);
        return !named.isEmpty() ? named : new ItemStack(switch (quest.trigger()) {
            case "biomes_explored" -> Items.FILLED_MAP;
            case "machine_output" -> ModBlocks.SMELTER_CONTROLLER.get();
            case "milestone_delivered", "stage_opened" -> ModBlocks.SPACE_ELEVATOR.get();
            default -> Items.WRITABLE_BOOK;
        });
    }

    private static ItemStack named(MinecraftServer server, QuestDef quest) {
        if (argument(quest, "advancement") != null) {
            AdvancementHolder advancement = advancement(server, quest);
            return advancement == null ? ItemStack.EMPTY : advancement.value().display().map(display -> display.getIcon().copy()).orElse(ItemStack.EMPTY);
        }
        for (String field : List.of("item", "block", "multiblock")) {
            ResourceLocation id = argument(quest, field) == null ? null : ResourceLocation.tryParse(argument(quest, field));
            if (id != null) {
                return field.equals("item") ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : new ItemStack(BuiltInRegistries.BLOCK.get(id));
            }
        }
        return ItemStack.EMPTY;
    }

    private static void toast(ServerPlayer player, ClientboundAchievementToastPacket.Kind kind, ItemStack icon, Component title, Component detail) {
        TutorialUi.sendTo(player, new ClientboundAchievementToastPacket(kind, icon, kind == ClientboundAchievementToastPacket.Kind.LEVEL ? "gold" : "bronze", title, detail));
    }

    /** How far the player is, at most the target. */
    public static long progress(ServerPlayer player, QuestDef quest) {
        AchievementState state = player.getData(ModAttachments.QUESTS);
        if (state.has(quest.id(), QuestDef.DONE)) {
            return quest.target();
        }
        long value = quest.isCounter() ? state.progressOf(quest.id())
                : already(player, quest).map(event -> event.args().get("value") instanceof Number n ? n.longValue() : 0L).orElse(0L);
        return Math.min(quest.target(), value);
    }

    private static boolean isOpen(ServerPlayer player, QuestDef quest) {
        return isInThisPack(player.server, quest) && Conditions.all(quest.conditions(), quest.id(), Tutorials.context(player));
    }

    private static boolean isInThisPack(MinecraftServer server, QuestDef quest) {
        return exists(BuiltInRegistries.ITEM, quest, "item") && exists(BuiltInRegistries.BLOCK, quest, "block")
                && exists(BuiltInRegistries.BLOCK, quest, "multiblock") && exists(BuiltInRegistries.ENTITY_TYPE, quest, "entity")
                && (argument(quest, "stat") == null || Achievements.isKnownStat(argument(quest, "stat")))
                && (argument(quest, "advancement") == null || advancement(server, quest) != null);
    }

    private static boolean exists(Registry<?> registry, QuestDef quest, String field) {
        String id = argument(quest, field);
        ResourceLocation location = id == null ? null : ResourceLocation.tryParse(id);
        return id == null || location != null && registry.containsKey(location);
    }

    private static @Nullable String argument(QuestDef quest, String field) {
        return quest.criteria().has(field) ? quest.criteria().get(field).getAsString() : null;
    }

    private static @Nullable AdvancementHolder advancement(MinecraftServer server, QuestDef quest) {
        ResourceLocation id = ResourceLocation.tryParse(argument(quest, "advancement"));
        return id == null ? null : server.getAdvancements().get(id);
    }

    public static void fire(ServerPlayer player, TriggerEvent event) {
        List<QuestDef> listening = byTrigger.getOrDefault(event.trigger(), List.of());
        if (!listening.isEmpty() && counts(player)) {
            PathState paths = player.getData(ModAttachments.PATHS);
            advance(player, listening.stream().filter(quest -> paths.isActive(quest.path())).toList(), event);
        }
    }

    /** As for achievements: nothing in creative, nothing in a tutorial plot. */
    private static boolean counts(ServerPlayer player) {
        return !player.isCreative() && !player.isSpectator() && !TutorialDimension.isIn(player);
    }

    private static void advance(ServerPlayer player, Collection<QuestDef> quests, TriggerEvent event) {
        AchievementState before = player.getData(ModAttachments.QUESTS);
        long now = System.currentTimeMillis();
        GoalEvaluator.Outcome<QuestDef> outcome = GoalEvaluator.evaluate(before, quests, event, now, quest -> isOpen(player, quest));
        if (outcome.state() != before) {
            player.setData(ModAttachments.QUESTS, outcome.state());
        }
        for (GoalEvaluator.Reached<QuestDef> reached : outcome.reached()) {
            QuestDef quest = reached.goal();
            QuestOutbox.get(player.server).add(player.getUUID(), quest.id(), quest.path(), now);
            toast(player, ClientboundAchievementToastPacket.Kind.QUEST, icon(player.server, quest), PathTitles.text(quest.name()),
                    Component.translatable("toast.arffornia.quest.gain", quest.xp(), quest.arffs()));
        }
        if (!outcome.reached().isEmpty()) {
            flush(player.server, player.getUUID());
        }
    }

    /** What the player had before the quest opened to them (an advancement, biomes, a statistic) counts as soon as it does. */
    private static void catchUp(ServerPlayer player) {
        if (!counts(player)) {
            return;
        }
        for (QuestDef quest : player.getData(ModAttachments.PATHS).active().map(catalogue::of).orElse(List.of())) {
            if (!player.getData(ModAttachments.QUESTS).has(quest.id(), QuestDef.DONE)) {
                already(player, quest).ifPresent(event -> advance(player, List.of(quest), event));
            }
        }
    }

    /** What the game remembers of the quest, told as the event it came from. */
    private static Optional<TriggerEvent> already(ServerPlayer player, QuestDef quest) {
        if (quest.isCounter()) {
            return Optional.empty();
        }
        return switch (quest.trigger()) {
            case "advancement_earned" -> Optional.ofNullable(argument(quest, "advancement")).map(id -> advancement(player.server, quest))
                    .filter(advancement -> player.getAdvancements().getOrStartProgress(advancement).isDone())
                    .map(advancement -> TriggerEvent.of("advancement_earned", Map.of("advancement", advancement.id().toString())));
            case "biomes_explored" -> Optional.of(TriggerEvent.of("biomes_explored", Map.of("value", TriggerEvents.biomesExplored(player))));
            case "stat_reached" -> Optional.ofNullable(argument(quest, "stat")).flatMap(stat -> Achievements.statValue(player, stat)
                    .map(value -> TriggerEvent.of("stat_reached", Map.of("stat", stat, "value", value))));
            default -> Optional.empty();
        };
    }

    // ------------------------------------------------------------------ reporting

    private static void tourDone(ServerPlayer player) {
        if (!player.getData(ModAttachments.PATHS).reported().contains(QuestOutbox.TOUR)) {
            QuestOutbox.get(player.server).add(player.getUUID(), QuestOutbox.TOUR, "", System.currentTimeMillis());
            flush(player.server, player.getUUID());
        }
    }

    /** Sends what the player finished, one at a time; completes when nothing is left or the website stopped answering. */
    public static CompletableFuture<Void> flush(MinecraftServer server, UUID player) {
        CompletableFuture<Void> underWay = SENDING.get(player);
        if (underWay != null) {
            return underWay;
        }
        CompletableFuture<Void> round = new CompletableFuture<>();
        SENDING.put(player, round);
        sendNext(server, player, round);
        return round;
    }

    private static void sendNext(MinecraftServer server, UUID player, CompletableFuture<Void> round) {
        Optional<QuestOutbox.Entry> next = QuestOutbox.get(server).next(player);
        if (next.isEmpty()) {
            SENDING.remove(player);
            round.complete(null);
            return;
        }
        QuestOutbox.Entry entry = next.get();
        PathsClient client = PathMeeting.client();
        CompletableFuture<PathsClient.Answer> sent = entry.isTour() ? client.tourDone(player)
                : client.questDone(player, entry.path(), entry.quest(), entry.idempotencyKey());
        sent.exceptionally(error -> PathsClient.Answer.of(PathsClient.Verdict.RETRY)).thenAcceptAsync(answer -> {
            if (take(server, entry, answer)) {
                sendNext(server, player, round);
            } else {
                SENDING.remove(player);
                round.complete(null);
            }
        }, server).exceptionally(error -> {
            Arffornia.LOGGER.error("Quests: taking the answer on {} for {} failed", entry.quest(), player, error);
            QuestOutbox.get(server).retryLater(entry);
            SENDING.remove(player);
            round.complete(null);
            return null;
        });
    }

    /** @return whether to go on with the next one */
    private static boolean take(MinecraftServer server, QuestOutbox.Entry entry, PathsClient.Answer answer) {
        QuestOutbox outbox = QuestOutbox.get(server);
        ServerPlayer online = server.getPlayerList().getPlayer(entry.player());
        switch (answer.verdict()) {
            case SETTLED, UNKNOWN_QUEST -> {
                boolean stillOurs = outbox.settle(entry);
                if (stillOurs && online != null) {
                    online.setData(ModAttachments.PATHS, online.getData(ModAttachments.PATHS).withReported(entry.quest()));
                    if (answer.state() != null) {
                        // The player may have changed path while the answer was on its way.
                        if (answer.state().active().equals(online.getData(ModAttachments.PATHS).active())) {
                            accept(online, answer.state());
                        } else {
                            PathMeeting.refreshNow(online);
                        }
                    }
                }
                if (answer.verdict() == PathsClient.Verdict.UNKNOWN_QUEST) {
                    refreshCatalogue(server);
                }
            }
            case NOT_ACTIVE -> {
                outbox.hold(entry);
                if (online != null) {
                    PathMeeting.refreshNow(online);
                }
            }
            case REFUSED -> outbox.settle(entry);
            case RETRY -> {
                if (System.currentTimeMillis() - entry.finishedAt() > MAX_AGE_MS) {
                    Arffornia.LOGGER.warn("Quests: no answer on {} for {} in two weeks, waiting for their next visit", entry.quest(), entry.player());
                    outbox.settle(entry);
                } else {
                    outbox.retryLater(entry);
                }
                return false;
            }
        }
        return true;
    }
}
