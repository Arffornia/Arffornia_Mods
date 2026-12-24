package fr.thegostsniperfr.arffornia.contract;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.AchievementCatalogue;
import fr.thegostsniperfr.arffornia.achievement.AchievementState;
import fr.thegostsniperfr.arffornia.achievement.GoalEvaluator;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.paths.PathTitles;
import fr.thegostsniperfr.arffornia.paths.QuestOutbox;
import fr.thegostsniperfr.arffornia.paths.Quests;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.IOUtilities;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The contract of the week (spec 033). The website picks it, decides which shares count and pays; this counts what each
 * player does by hand with the quests' evaluation, sends each finished share through the {@link QuestOutbox}, and shows
 * what the website answered. Without a contract it says nothing. Call on the server thread.
 */
public final class Contracts {
    private static final long POLL_MS = 60_000;
    /** A contract runs two weeks at most and takes shares for two more. */
    private static final long MAX_AGE_MS = 30L * 24 * 3600 * 1000;

    private static @Nullable ContractsClient client;
    private static @Nullable Contract current;
    private static String cached = "";
    private static String skipped = "";
    private static final String OFF = "the website has no contracts";
    /** One for each endpoint: reading may work while sending does not. */
    private static Pace polls = new Pace();
    private static Pace sends = new Pace();
    private static long nextPollAt;
    private static boolean polling;
    /** Requests are numbered as they leave: an answer older than the one shown would take shares back. */
    private static long asked;
    private static long shown;
    private static Consumer<ServerPlayer> rewardWaiting = player -> {
    };

    public static final TriggerBus.Listener LISTENER = new TriggerBus.Listener() {
        @Override
        public boolean listens(String trigger) {
            return current != null && current.trigger().equals(trigger);
        }

        @Override
        public void on(ServerPlayer player, TriggerEvent event) {
            count(player, event);
        }
    };

    private Contracts() {
    }

    public static ContractsClient client() {
        if (client == null) {
            client = ProgressionBackends.isFake() ? new InMemoryContractsClient()
                    : new HttpContractsClient(ArfforniaApiService.getInstance().http(), ArfforniaApiService.getInstance()::ensurePlayerExists);
        }
        return client;
    }

    public static Optional<Contract> current() {
        return Optional.ofNullable(current);
    }

    /** What to do when the website has just paid a player who is here. */
    public static void onRewardWaiting(Consumer<ServerPlayer> announce) {
        rewardWaiting = announce;
    }

    // ------------------------------------------------------------------ the website's contract

    private static Path cacheFile() {
        return FMLPaths.GAMEDIR.get().resolve("arffornia").resolve("contract.json");
    }

    static void start(MinecraftServer server) {
        current = null;
        cached = "";
        skipped = "";
        polls = new Pace();
        sends = new Pace();
        nextPollAt = 0;
        polling = false;
        if (!ProgressionBackends.isFake() && Files.isRegularFile(cacheFile())) {
            try {
                show(server, JsonParser.parseString(Files.readString(cacheFile())));
            } catch (IOException | RuntimeException e) {
                Arffornia.LOGGER.error("Could not read the contract cache {}: {}", cacheFile(), e.getMessage());
            }
        }
    }

    static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (!ProgressionBackends.isFake() && !polling && now >= nextPollAt && !polls.rests(now)) {
            refresh(server);
        }
    }

    /** Asks for the contract, then sends the shares that waited for the website to answer. */
    public static void refresh(MinecraftServer server) {
        long order = ++asked;
        polling = true;
        client().current().thenAcceptAsync(answer -> {
            polling = false;
            nextPollAt = System.currentTimeMillis() + POLL_MS;
            boolean isBack = polls.isTroubled();
            if (heard(server, polls, answer, order)) {
                if (isBack) {
                    sends.answered();
                }
                QuestOutbox.get(server).senders().forEach(player -> Quests.flush(server, player));
            }
        }, server);
    }

    /** Whether a share may leave now. */
    public static boolean canSend() {
        return !sends.rests(System.currentTimeMillis());
    }

    /** @return whether the website answered */
    private static boolean heard(MinecraftServer server, Pace pace, ContractsClient.Answer answer, long order) {
        long now = System.currentTimeMillis();
        switch (answer.status()) {
            case OK, REFUSED -> pace.answered();
            case OFF -> {
                boolean isNew = polls.off(now, OFF);
                if (sends.off(now, OFF) || isNew) {
                    log(OFF);
                }
                accept(server, order, null);
            }
            case FAILED -> {
                if (pace.failed(now, answer.retryAfterMs(), answer.trouble())) {
                    log(answer.trouble());
                }
            }
        }
        if (answer.status() == ContractsClient.Status.OK) {
            accept(server, order, answer.body().get("contract"));
        }
        return answer.status() == ContractsClient.Status.OK;
    }

    private static void log(String trouble) {
        Arffornia.LOGGER.warn("Contract of the week: {}; asking again from time to time", trouble);
    }

    private static void accept(MinecraftServer server, long order, @Nullable JsonElement contract) {
        if (order > shown) {
            shown = order;
            show(server, contract);
        }
    }

    private static void show(MinecraftServer server, @Nullable JsonElement json) {
        Contract before = current;
        current = json == null || json.isJsonNull() ? null : read(server, json);
        if (current != null) {
            QuestOutbox.get(server).startContract(current.number());
        }
        String text = String.valueOf(json);
        if (!text.equals(cached) && !ProgressionBackends.isFake()) {
            AchievementCatalogue.writeCache(cacheFile(), text);
        }
        cached = text;
        if (before != null && current != null && before.number() == current.number()) {
            announceStep(server, before, current);
        }
    }

    private static @Nullable Contract read(MinecraftServer server, JsonElement json) {
        String problem;
        try {
            Contract contract = Contract.parse(json.getAsJsonObject());
            if (Quests.isInThisPack(server, contract)) {
                return contract;
            }
            problem = "it asks for something this server does not have";
        } catch (RuntimeException e) {
            problem = e.getMessage();
        }
        String number = json.isJsonObject() ? String.valueOf(json.getAsJsonObject().get("id")) : "one it cannot read";
        if (!number.equals(skipped)) {
            skipped = number;
            Arffornia.LOGGER.warn("Contract of the week: hiding {}: {}", number, problem);
        }
        return null;
    }

    // ------------------------------------------------------------------ counting

    private static void count(ServerPlayer player, TriggerEvent event) {
        Contract contract = current;
        QuestOutbox outbox = QuestOutbox.get(player.server);
        QuestOutbox.Tally tally = outbox.tally(player.getUUID());
        if (contract == null || tally.full() || !Quests.counts(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        GoalEvaluator.Outcome<Contract> outcome = GoalEvaluator.evaluate(AchievementState.EMPTY.withProgress(contract.id(), tally.count()), List.of(contract), event, now,
                goal -> isOpenTo(player, goal));
        if (outcome.counted().isEmpty()) {
            return;
        }
        long total = outcome.counted().getFirst().after();
        outbox.setTally(player.getUUID(), new QuestOutbox.Tally(total % contract.target(), tally.shares(), false));
        for (long share = 0; share < total / contract.target(); share++) {
            outbox.addShare(player.getUUID(), now);
        }
        if (total >= contract.target()) {
            // Written before it leaves: a crash must neither lose a share nor send it under a second number.
            writeNow(player.server);
            Quests.flush(player.server, player.getUUID());
        }
    }

    /** The game's own save only queues the file. */
    private static void writeNow(MinecraftServer server) {
        server.overworld().getDataStorage().save();
        IOUtilities.waitUntilIOWorkerComplete();
    }

    private static boolean isOpenTo(ServerPlayer player, Contract contract) {
        return Conditions.all(contract.conditions(), contract.id(), Tutorials.context(player));
    }

    // ------------------------------------------------------------------ sending

    /** Completes once the answer is dealt with; a share the website did not take waits in the outbox. */
    public static CompletableFuture<Void> send(MinecraftServer server, QuestOutbox.Entry entry) {
        long order = ++asked;
        long contract = entry.contract().orElseThrow();
        return client().deliver(new ContractsClient.Delivery(UUID.fromString(entry.quest()), contract, entry.player(), entry.finishedAt()))
                .thenComposeAsync(answer -> {
                    JsonObject result = resultOf(answer);
                    if (answer.status() == ContractsClient.Status.OK && result == null) {
                        answer = ContractsClient.Answer.failed("an answer without a result");
                    }
                    heard(server, sends, answer, order);
                    return switch (answer.status()) {
                        case OK -> take(server, entry, result);
                        case REFUSED -> {
                            Arffornia.LOGGER.error("Contract of the week: the website refuses share {} of {}", entry.quest(), entry.player());
                            QuestOutbox.get(server).settle(entry);
                            yield CompletableFuture.completedFuture(null);
                        }
                        case OFF, FAILED -> {
                            if (System.currentTimeMillis() - entry.finishedAt() > MAX_AGE_MS) {
                                QuestOutbox.get(server).settle(entry);
                            }
                            yield CompletableFuture.completedFuture(null);
                        }
                    };
                }, server).exceptionally(error -> {
                    Arffornia.LOGGER.error("Contract of the week: share {} was not dealt with", entry.quest(), error);
                    sends.failed(System.currentTimeMillis(), 0, "a share was not dealt with");
                    return null;
                });
    }

    private static @Nullable JsonObject resultOf(ContractsClient.Answer answer) {
        return answer.body().get("results") instanceof JsonArray results && results.size() == 1 && results.get(0).isJsonObject()
                ? results.get(0).getAsJsonObject() : null;
    }

    private static CompletableFuture<Void> take(MinecraftServer server, QuestOutbox.Entry entry, JsonObject result) {
        QuestOutbox outbox = QuestOutbox.get(server);
        String reason = result.get("reason") instanceof JsonPrimitive text ? text.getAsString() : "";
        if (reason.equals("unknown_player")) {
            return introduce(server, entry);
        }
        int shares = result.get("player_crates").getAsInt();
        ServerPlayer online = server.getPlayerList().getPlayer(entry.player());
        boolean accepted = reason.isEmpty();
        boolean isFirst = accepted && shares == 1;
        outbox.settle(entry);
        boolean moreToCome = outbox.hasShare(entry.player());
        Contract contract = current;
        if (contract == null || contract.number() != entry.contract().orElseThrow()) {
            if (online != null && isFirst) {
                toast(online, ItemStack.EMPTY, "only_share", Component.empty());
                rewardWaiting.accept(online);
            } else if (online != null && !accepted && !moreToCome) {
                toast(online, ItemStack.EMPTY, "closed", Component.empty());
            }
            return CompletableFuture.completedFuture(null);
        }
        QuestOutbox.Tally tally = outbox.tally(entry.player());
        boolean isFull = !accepted || hasDoneAll(shares, contract);
        outbox.setTally(entry.player(), new QuestOutbox.Tally(tally.count(), shares, isFull || tally.full()));
        if (online == null) {
            return CompletableFuture.completedFuture(null);
        }
        if (isFirst) {
            tell(online, contract, isFull ? "only_share" : "first_share");
            if (contract.completed()) {
                rewardWaiting.accept(online);
            }
        } else if (isFull && !tally.full()) {
            tell(online, contract, shares >= contract.shareMax() ? "share_limit" : "goal_covered");
        } else if (accepted && !moreToCome) {
            // Several shares of one craft: one notice, with the last answer.
            tell(online, contract, "share");
        }
        return CompletableFuture.completedFuture(null);
    }

    private static CompletableFuture<Void> introduce(MinecraftServer server, QuestOutbox.Entry entry) {
        ServerPlayer online = server.getPlayerList().getPlayer(entry.player());
        String name = online != null ? online.getGameProfile().getName()
                : server.getProfileCache() == null ? null : server.getProfileCache().get(entry.player()).map(GameProfile::getName).orElse(null);
        // One try per round: the share waits while the website sorts the player out.
        sends.failed(System.currentTimeMillis(), 0, "unknown player");
        return name == null ? CompletableFuture.completedFuture(null) : client().ensurePlayer(entry.player(), name).thenAcceptAsync(known -> {
            if (known) {
                QuestOutbox.get(server).renumber(entry);
                writeNow(server);
            }
        }, server);
    }

    // ------------------------------------------------------------------ showing

    private static void tell(ServerPlayer player, Contract contract, String text) {
        toast(player, icon(contract), text, ServerLang.translatable("toast.arffornia.contract.together", contract.delivered(), contract.goal()));
    }

    private static void toast(ServerPlayer player, ItemStack icon, String text, Component detail) {
        TutorialUi.sendTo(player, new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.CONTRACT, icon, "bronze",
                ServerLang.translatable("toast.arffornia.contract." + text), detail));
    }

    private static void announceStep(MinecraftServer server, Contract before, Contract now) {
        boolean completed = now.completed() && !before.completed();
        if (!completed && now.lifted() <= before.lifted()) {
            return;
        }
        Component line = line(completed ? "completed" : "step", now.lifted(), now.goal());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!TutorialDimension.isIn(player)) {
                player.sendSystemMessage(line);
            }
            if (completed && QuestOutbox.get(server).tally(player.getUUID()).shares() > 0) {
                rewardWaiting.accept(player);
            }
        }
    }

    /** One line about the contract, when there is something this player can do or did. */
    public static void onJoin(ServerPlayer player) {
        Contract contract = current;
        if (contract == null || TutorialDimension.isIn(player) || !isOpenTo(player, contract)) {
            return;
        }
        Component task = PathTitles.text(contract.task());
        if (hasDoneAll(player, contract)) {
            player.sendSystemMessage(contract.completed() ? line("join_completed") : line("join_done", contract.delivered(), contract.goal()));
        } else {
            player.sendSystemMessage(contract.completed() ? line("join_last_chance", task) : line("join", contract.delivered(), contract.goal(), task));
        }
    }

    /** Once the goal is covered, only the first share of a player still counts. */
    private static boolean hasDoneAll(ServerPlayer player, Contract contract) {
        QuestOutbox.Tally tally = QuestOutbox.get(player.server).tally(player.getUUID());
        return tally.full() || hasDoneAll(tally.shares(), contract);
    }

    private static boolean hasDoneAll(int shares, Contract contract) {
        return shares >= contract.shareMax() || shares > 0 && (contract.completed() || contract.goalCovered());
    }

    private static MutableComponent line(String key, Object... args) {
        return ServerLang.translatable("chat.arffornia.contract.label").withStyle(ChatFormatting.GOLD).append(" ")
                .append(ServerLang.translatable("chat.arffornia.contract." + key, args).withStyle(ChatFormatting.WHITE));
    }

    /** The contract for the player's path screen. */
    public static Optional<ClientboundPathsPacket.Contract> standing(ServerPlayer player) {
        return current().filter(contract -> isOpenTo(player, contract)).map(contract -> {
            int target = (int) Math.min(Integer.MAX_VALUE, contract.target());
            int progress = hasDoneAll(player, contract) ? target : (int) QuestOutbox.get(player.server).tally(player.getUUID()).count();
            return new ClientboundPathsPacket.Contract(icon(contract), PathTitles.text(contract.task()), progress, target, contract.delivered(), contract.goal());
        });
    }

    private static ItemStack icon(Contract contract) {
        ResourceLocation id = ResourceLocation.tryParse(contract.icon());
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id));
    }
}
