package fr.thegostsniperfr.arffornia.achievement;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementFireworkPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementsScreenPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The achievement engine of the game server (spec 024): evaluates game triggers against the catalogue, records unlocks
 * in the player attachment and the outbox, and shows them (toast, firework, chat line). It also runs the loops: outbox
 * flush, web notices, catalogue refresh and statistic checks. The website is the record; this is its copy.
 */
public final class Achievements {
    private static final int FLUSH_TICKS = 20 * 20;
    private static final int NOTICE_TICKS = 20 * 60;
    private static final int CATALOGUE_TICKS = 20 * 60 * 5;
    private static final int STAT_TICKS = 20 * 60 * 5;
    private static final int PROGRESS_SEND_TICKS = 20 * 60;
    private static final int BATCH = 100;

    /** What a delivery in the Space Elevator fires, the stage it opens included. */
    private static final Set<String> LAUNCH_TRIGGERS = Set.of("milestone_delivered", "stage_opened");

    private static volatile AchievementCatalogue catalogue = AchievementCatalogue.EMPTY;
    /** The catalogue's game achievements by trigger, so a machine craft nobody listens to costs a map lookup. */
    private static volatile Map<String, List<AchievementDef>> listeners = Map.of();
    private static AchievementsClient client = new InMemoryAchievementsClient();
    private static final Map<UUID, Boolean> SHOW_BADGES = new ConcurrentHashMap<>();
    private static final Set<UUID> NOTICES_IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static boolean flushing;
    private static long ticks;

    private Achievements() {
    }

    public static AchievementCatalogue catalogue() {
        return catalogue;
    }

    public static AchievementsClient client() {
        return client;
    }

    static Path cacheFile() {
        return FMLPaths.GAMEDIR.get().resolve("arffornia").resolve("achievements.json");
    }

    // ------------------------------------------------------------------ lifecycle

    /** Loads the cached catalogue (or the bundled starting one) at once, then asks the website for a newer one. */
    public static void start(MinecraftServer server, AchievementsClient websiteClient) {
        client = websiteClient;
        ticks = 0;
        setCatalogue(AchievementCatalogue.readCache(cacheFile()).orElseGet(AchievementCatalogue::bundled));
        Arffornia.LOGGER.info("Achievements: catalogue version {} with {} entries", catalogue.version(), catalogue.achievements().size());
        refreshCatalogue(server, false);
    }

    /** {@code force} reloads even when the version did not change ({@code /achievements admin reload}). */
    public static void refreshCatalogue(MinecraftServer server, boolean force) {
        client.catalogue(force ? -1 : catalogue.version()).thenAcceptAsync(answer -> answer.ifPresent(fresh -> {
            if (fresh.json() == null) {
                return;
            }
            AchievementCatalogue parsed = AchievementCatalogue.parse(fresh.json());
            AchievementCatalogue.writeCache(cacheFile(), fresh.json());
            setCatalogue(parsed);
            Arffornia.LOGGER.info("Achievements: catalogue version {} loaded ({} entries)", parsed.version(), parsed.achievements().size());
        }), server);
    }

    /** For GameTests: evaluate a given catalogue. */
    public static void useCatalogue(AchievementCatalogue testCatalogue) {
        setCatalogue(testCatalogue);
    }

    private static void setCatalogue(AchievementCatalogue next) {
        listeners = Map.copyOf(next.listeners());
        catalogue = next;
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        if (ticks % FLUSH_TICKS == 0) {
            flush(server);
        }
        if (ticks % PROGRESS_SEND_TICKS == 0) {
            sendProgress(server);
        }
        if (ticks % NOTICE_TICKS == 0) {
            server.getPlayerList().getPlayers().forEach(Achievements::fetchNotices);
        }
        if (ticks % CATALOGUE_TICKS == 0) {
            refreshCatalogue(server, false);
        }
        if (ticks % STAT_TICKS == 0) {
            server.getPlayerList().getPlayers().forEach(Achievements::checkStats);
        }
    }

    /** Copies the website record into the attachment, then shows the web unlocks the player has not seen. */
    public static void onJoin(ServerPlayer player) {
        MinecraftServer server = player.server;
        UUID uuid = player.getUUID();
        client.record(uuid).thenAcceptAsync(record -> {
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (online == null) {
                return;
            }
            record.ifPresent(r -> {
                SHOW_BADGES.put(uuid, r.showBadges());
                AchievementState state = online.getData(ModAttachments.ACHIEVEMENTS);
                online.setData(ModAttachments.ACHIEVEMENTS, state.mergedWithRecord(r.unlocks(), r.progress(), AchievementOutbox.get(server).pendingKeys(uuid)));
            });
            fetchNotices(online);
            checkStats(online);
        }, server);
    }

    public static void onLeave(ServerPlayer player) {
        SHOW_BADGES.remove(player.getUUID());
    }

    // ------------------------------------------------------------------ evaluation

    /** Whether a published achievement listens to this trigger, so busy events (every mob death) skip building one. */
    public static boolean listens(String trigger) {
        return listeners.containsKey(trigger);
    }

    /** The engine's subscription to the {@link TriggerBus}. */
    public static final TriggerBus.Listener LISTENER = new TriggerBus.Listener() {
        @Override
        public boolean listens(String trigger) {
            return Achievements.listens(trigger);
        }

        /** Spec 024: events in a tutorial plot count for nothing, except the tour's own completion. */
        @Override
        public void on(ServerPlayer player, TriggerEvent event) {
            if (!TutorialDimension.isIn(player) || "tutorial_completed".equals(event.trigger())) {
                fire(player, event);
            }
        }
    };

    /** Fires a game trigger for a player. Call on the server thread. */
    public static void fire(ServerPlayer player, TriggerEvent event) {
        fire(player, event, false);
    }

    /** {@code anyGameMode}: {@code /achievements admin test}, run by an admin who is usually in creative. */
    public static void fire(ServerPlayer player, TriggerEvent event, boolean anyGameMode) {
        List<AchievementDef> candidates = listeners.getOrDefault(event.trigger(), List.of());
        if (candidates.isEmpty() || !anyGameMode && (player.isCreative() || player.isSpectator())) {
            return;
        }
        Instant now = Instant.now();
        AchievementState original = player.getData(ModAttachments.ACHIEVEMENTS);
        AchievementState state = original;
        List<Pending> unlocks = new ArrayList<>();
        for (AchievementDef def : candidates) {
            Set<Integer> held = state.levelsOf(def.id());
            if (held.size() >= def.levels().size() || !def.inWindow(now) || !Criteria.matches(def, event)
                    || !Conditions.all(def.conditions(), def.id(), context(player, event))) {
                continue;
            }
            List<AchievementDef.Level> reached;
            if (def.isCounter()) {
                if (def.distinctPositions()) {
                    String position = event.position().orElse(null);
                    if (position == null || state.hasPosition(def.id(), position)) {
                        continue;
                    }
                    state = state.withPosition(def.id(), position);
                }
                long before = state.progressOf(def.id());
                long after = before + Math.max(0, Criteria.increment(def, event));
                state = state.withProgress(def.id(), after);
                AchievementOutbox.get(player.server).setProgress(player.getUUID(), def.id(), after);
                reached = Ladder.reached(def.levels(), after, held);
                if (reached.isEmpty()) {
                    Optional<AchievementDef.Level> half = Ladder.halfWayCrossed(def.levels(), before, after, held);
                    half.ifPresent(level -> sendProgressToast(player, def, level, after));
                }
            } else {
                long value = event.args().get("value") instanceof Number n ? n.longValue() : 1L;
                reached = Ladder.reached(def.levels(), value, held);
            }
            for (AchievementDef.Level level : reached) {
                state = state.withUnlock(def.id(), level.level(), now.toEpochMilli());
                unlocks.add(new Pending(def, level));
            }
        }
        if (state != original) {
            player.setData(ModAttachments.ACHIEVEMENTS, state);
        }
        for (Pending pending : unlocks) {
            unlocked(player, pending.def(), pending.level(), event, now.toEpochMilli());
        }
    }

    private record Pending(AchievementDef def, AchievementDef.Level level) {
    }

    private static void unlocked(ServerPlayer player, AchievementDef def, AchievementDef.Level level, TriggerEvent event, long at) {
        MinecraftServer server = player.server;
        Optional<FTBTeamsParty.Party> party = party(player.getUUID());
        AchievementOutbox outbox = AchievementOutbox.get(server);
        outbox.addUnlock(player.getUUID(), def.id(), level.level(), at, party.map(FTBTeamsParty.Party::id), true);
        if (def.criteria().toString().contains("first_on_server")) {
            AchievementFirsts.get(server).claim(firstKey(def, event), party.map(FTBTeamsParty.Party::id).orElse(player.getUUID().toString()));
        }
        celebrate(player, def, level, true);
        announce(player, def, level, LAUNCH_TRIGGERS.contains(event.trigger()));

        // D7: a team achievement is earned by every member in the team when it fires, online or not.
        if (def.isTeam() && party.isPresent()) {
            for (UUID member : party.get().members()) {
                if (member.equals(player.getUUID())) {
                    continue;
                }
                ServerPlayer online = server.getPlayerList().getPlayer(member);
                if (online != null) {
                    AchievementState state = online.getData(ModAttachments.ACHIEVEMENTS);
                    if (state.has(def.id(), level.level())) {
                        continue;
                    }
                    online.setData(ModAttachments.ACHIEVEMENTS, state.withUnlock(def.id(), level.level(), at));
                    celebrate(online, def, level, true);
                }
                outbox.addUnlock(member, def.id(), level.level(), at, party.map(FTBTeamsParty.Party::id), online != null);
            }
        }
        flush(server);
    }

    private static Optional<FTBTeamsParty.Party> party(UUID player) {
        return ModList.get().isLoaded("ftbteams") ? FTBTeamsParty.of(player) : Optional.empty();
    }

    static String firstKey(AchievementDef def, TriggerEvent event) {
        Object stage = event.args().get("stage");
        return stage == null ? def.id() : def.id() + "|" + stage;
    }

    private static Conditions.Context context(ServerPlayer player, TriggerEvent event) {
        return new Conditions.Context() {
            @Override
            public long dayTime() {
                return player.level().getDayTime();
            }

            @Override
            public String dimension() {
                return player.level().dimension().location().toString();
            }

            @Override
            public boolean blockNearby(String block, int radius, boolean below) {
                BlockPos origin = event.position().map(Achievements::parsePos).orElse(player.blockPosition());
                int r = Math.min(Math.max(radius, 1), 16);
                for (BlockPos pos : below
                        ? BlockPos.betweenClosed(origin.below(r), origin.below())
                        : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
                    if (isBlock(player.level().getBlockState(pos).getBlock(), block)) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public boolean inTeam() {
                return party(player.getUUID()).isPresent();
            }

            @Override
            public int stage() {
                return Progressions.find(player.server, Progressions.activeProgressionOf(player)).map(s -> Math.max(1, s.openStage())).orElse(1);
            }

            @Override
            public boolean hasPermission(String node) {
                return player.hasPermissions(2);
            }

            @Override
            public boolean firstOnServer(String achievementId) {
                String owner = party(player.getUUID()).map(FTBTeamsParty.Party::id).orElse(player.getUUID().toString());
                return catalogue.find(achievementId).map(def -> AchievementFirsts.get(player.server).isFree(firstKey(def, event), owner)).orElse(false);
            }
        };
    }

    /** The Space Elevator is two blocks: its upper part counts as the elevator. */
    private static boolean isBlock(Block block, String id) {
        String actual = BuiltInRegistries.BLOCK.getKey(block).toString();
        return actual.equals(id) || (id.equals("arffornia:space_elevator") && actual.equals("arffornia:space_elevator_part_block"));
    }

    public static String pos(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    static BlockPos parsePos(String pos) {
        String[] p = pos.split(",");
        return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }

    /** {@code stat_reached}: vanilla statistics, checked on join and every 5 minutes. */
    private static void checkStats(ServerPlayer player) {
        for (AchievementDef def : listeners.getOrDefault("stat_reached", List.of())) {
            if (!def.criteria().has("stat")) {
                continue;
            }
            statValue(player, def.criteria().get("stat").getAsString()).ifPresent(value ->
                    fire(player, TriggerEvent.of("stat_reached", Map.of("stat", def.criteria().get("stat").getAsString(), "value", value))));
        }
    }

    /** {@code minecraft:custom:minecraft.play_time}: only custom statistics are read. */
    public static Optional<Integer> statValue(ServerPlayer player, String stat) {
        String[] parts = stat.split(":", 3);
        if (parts.length != 3 || !"minecraft:custom".equals(parts[0] + ":" + parts[1])) {
            return Optional.empty();
        }
        ResourceLocation id = ResourceLocation.tryParse(parts[2].replaceFirst("\\.", ":"));
        if (id == null || !BuiltInRegistries.CUSTOM_STAT.containsKey(id)) {
            return Optional.empty();
        }
        // StatType.get looks the value up by identity: pass the registered instance, never a parsed copy.
        return Optional.of(player.getStats().getValue(Stats.CUSTOM.get(BuiltInRegistries.CUSTOM_STAT.get(id))));
    }

    // ------------------------------------------------------------------ the moment: toast, firework, chat

    static ItemStack icon(AchievementDef def) {
        ResourceLocation id = ResourceLocation.tryParse(def.iconItem());
        return id == null ? new ItemStack(Items.BARRIER) : new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    private static String language(ServerPlayer player) {
        return player.clientInformation().language();
    }

    private static void celebrate(ServerPlayer player, AchievementDef def, AchievementDef.Level level, boolean firework) {
        String language = language(player);
        if (def.showToast()) {
            ClientboundAchievementToastPacket.Kind kind = def.isSecret() ? ClientboundAchievementToastPacket.Kind.SECRET : ClientboundAchievementToastPacket.Kind.UNLOCKED;
            PacketDistributor.sendToPlayer(player, new ClientboundAchievementToastPacket(kind, icon(def), level.tier().id(),
                    WebsiteText.of(def.nameIn(language, level.level())), tierLine(level.tier())));
        }
        if (firework) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new ClientboundAchievementFireworkPacket(player.getX(), player.getY() + 2.5, player.getZ(), level.tier().id()));
        }
    }

    private static Component tierLine(Tier tier) {
        int points = catalogue.pointsOf(tier);
        return Component.translatable("toast.arffornia.achievement.tier", Component.translatable("achievement.arffornia.tier." + tier.id()), points);
    }

    private static void sendProgressToast(ServerPlayer player, AchievementDef def, AchievementDef.Level level, long value) {
        PacketDistributor.sendToPlayer(player, new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.PROGRESS, icon(def),
                level.tier().id(), WebsiteText.of(def.nameIn(language(player), level.level())),
                Component.translatable("toast.arffornia.achievement.progress", value, level.target())));
    }

    /**
     * The chat line (D4): {@code server} goes to everyone, {@code team} to the online team (or the player alone), in
     * each reader's language; a player with a private wall is announced to the team only. What {@code isFromLaunch}
     * reaches the team as cards: its chat has the line of the launch.
     */
    private static void announce(ServerPlayer player, AchievementDef def, AchievementDef.Level level, boolean isFromLaunch) {
        String announce = level.announce();
        if ("none".equals(announce)) {
            return;
        }
        boolean server = "server".equals(announce) && SHOW_BADGES.getOrDefault(player.getUUID(), true);
        Set<UUID> members = party(player.getUUID()).map(FTBTeamsParty.Party::members).orElse(Set.of(player.getUUID()));
        for (ServerPlayer reader : player.server.getPlayerList().getPlayers()) {
            boolean isMate = members.contains(reader.getUUID()), hasOwnCard = def.showToast()
                    && (reader == player || def.isTeam() && !reader.getData(ModAttachments.ACHIEVEMENTS).has(def.id(), level.level()));
            if (isMate && isFromLaunch && hasOwnCard) {
                continue;
            }
            if (isMate && isFromLaunch) {
                PacketDistributor.sendToPlayer(reader, teammateCard(player, def, level, language(reader)));
            } else if (isMate || server) {
                reader.sendSystemMessage(chatLine(player.getName().getString(), def, level, language(reader)));
            }
        }
    }

    private static ClientboundTeamNewsPacket teammateCard(ServerPlayer player, AchievementDef def, AchievementDef.Level level, String language) {
        return new ClientboundTeamNewsPacket(icon(def), WebsiteText.of(def.nameIn(language, level.level())), List.of(
                Component.translatable("toast.arffornia.achievement.by_teammate", player.getName()),
                WebsiteText.of(def.descriptionIn(language, level.level())), tierLine(level.tier())));
    }

    public static Component chatLine(String playerName, AchievementDef def, AchievementDef.Level level, @Nullable String language) {
        Component hover = Component.translatable("chat.arffornia.achievement.hover",
                WebsiteText.of(def.nameIn(language, level.level())).withStyle(ChatFormatting.BOLD),
                WebsiteText.of(def.descriptionIn(language, level.level())).withStyle(ChatFormatting.GRAY),
                Component.translatable("toast.arffornia.achievement.tier", Component.translatable("achievement.arffornia.tier." + level.tier().id()),
                        catalogue.pointsOf(level.tier())).withStyle(ChatFormatting.DARK_GRAY));
        MutableComponent badge = Component.translatable("chat.arffornia.achievement.badge", WebsiteText.of(def.nameIn(language, level.level())))
                .withStyle(style -> style.withColor(TextColor.fromRgb(level.tier().colour())).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
        String key = def.isSecret() ? "chat.arffornia.achievement.secret" : "chat.arffornia.achievement.unlocked";
        return Component.translatable(key, playerName, badge).withStyle(ChatFormatting.GRAY);
    }

    // ------------------------------------------------------------------ web unlocks reaching the game

    private static void fetchNotices(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!NOTICES_IN_FLIGHT.add(uuid)) {
            return;
        }
        MinecraftServer server = player.server;
        client.notices(uuid).whenComplete((r, e) -> NOTICES_IN_FLIGHT.remove(uuid)).thenAcceptAsync(answer -> answer.ifPresent(notices -> {
            ServerPlayer online = server.getPlayerList().getPlayer(uuid);
            if (online == null || notices.isEmpty()) {
                return;
            }
            NoticePlan plan = NoticePlan.of(online.getData(ModAttachments.ACHIEVEMENTS), notices);
            for (AchievementsClient.Notice notice : plan.celebrate()) {
                Optional<AchievementDef> def = catalogue.find(notice.achievementId());
                if (def.isPresent()) {
                    AchievementDef.Level level = def.get().level(notice.level()).orElse(def.get().levels().getFirst());
                    // Web unlocks get the toast and the chat line; the firework is for the moment itself (game unlocks).
                    celebrate(online, def.get(), level, false);
                    announce(online, def.get(), level, false);
                }
            }
            online.setData(ModAttachments.ACHIEVEMENTS, plan.state());
            if (plan.backfilled() > 0) {
                PacketDistributor.sendToPlayer(online, new ClientboundAchievementToastPacket(ClientboundAchievementToastPacket.Kind.BACKFILL,
                        new ItemStack(Items.NETHER_STAR), "gold", Component.translatable("toast.arffornia.achievement.backfill_title"),
                        Component.translatable("toast.arffornia.achievement.backfill", plan.backfilled())));
            }
            client.acknowledge(uuid, plan.acknowledge());
        }), server);
    }

    // ------------------------------------------------------------------ outbox

    public static void flush(MinecraftServer server) {
        AchievementOutbox outbox = AchievementOutbox.get(server);
        List<AchievementsClient.Unlock> batch = outbox.oldestUnlocks(BATCH);
        if (flushing || batch.isEmpty()) {
            return;
        }
        flushing = true;
        client.unlocks(batch).thenAcceptAsync(results -> {
            flushing = false;
            results.ifPresent(r -> outbox.settle(r, System.currentTimeMillis()));
        }, server);
    }

    private static void sendProgress(MinecraftServer server) {
        AchievementOutbox outbox = AchievementOutbox.get(server);
        List<AchievementsClient.Progress> batch = outbox.progressBatch(BATCH * 5);
        if (!batch.isEmpty()) {
            client.progress(batch).thenAcceptAsync(ok -> {
                if (ok) {
                    outbox.progressSent(batch);
                }
            }, server);
        }
    }

    // ------------------------------------------------------------------ the screen

    public static void openScreen(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, screenFor(player.getData(ModAttachments.ACHIEVEMENTS), language(player)));
    }

    /** The screen data of a player state, in a language; also used by the screenshot harness. */
    public static ClientboundAchievementsScreenPacket screenFor(AchievementState state, @Nullable String language) {
        List<ClientboundAchievementsScreenPacket.Entry> entries = new ArrayList<>();
        int score = 0;
        int earnedLevels = 0;
        int secretsLeft = 0;
        for (AchievementDef def : catalogue.achievements()) {
            Set<Integer> held = state.levelsOf(def.id());
            boolean retired = "retired".equals(def.status());
            for (int level : held) {
                score += def.level(level).map(l -> catalogue.pointsOf(l.tier())).orElse(0);
            }
            earnedLevels += held.size();
            if (held.isEmpty() && (retired || def.isSecret() || !def.isPublished() && !retired)) {
                secretsLeft += def.isSecret() && def.isPublished() ? 1 : 0;
                continue;
            }
            int top = held.stream().mapToInt(Integer::intValue).max().orElse(0);
            AchievementDef.Level shown = def.level(top).orElse(def.levels().getFirst());
            Optional<AchievementDef.Level> next = def.levels().stream().filter(l -> l.level() > top).findFirst();
            boolean masked = held.isEmpty() && def.isHidden();
            Component name = masked ? Component.translatable("gui.arffornia.achievements.hidden") : WebsiteText.of(def.nameIn(language, shown.level()));
            Component description = masked
                    ? WebsiteText.of(AchievementDef.text(def.hint(), language))
                    : WebsiteText.of(def.descriptionIn(language, next.filter(l -> !held.isEmpty()).orElse(shown).level()));
            long target = def.isCounter() ? next.map(AchievementDef.Level::target).orElse(0L) : 0L;
            Double share = def.rarity().get(shown.level());
            entries.add(new ClientboundAchievementsScreenPacket.Entry(def.id(), def.category(), masked ? ItemStack.EMPTY : icon(def),
                    shown.tier().id(), name, description, !held.isEmpty(), masked, retired,
                    held.isEmpty() ? 0 : state.unlocked().getOrDefault(AchievementState.key(def.id(), top), 0L),
                    Math.min(state.progressOf(def.id()), target), target, catalogue.pointsOf(shown.tier()), share == null ? -1f : share.floatValue()));
        }
        return new ClientboundAchievementsScreenPacket(score, earnedLevels, secretsLeft, entries);
    }

    /** Totals for {@code /achievements admin status}. */
    public static Map<String, Integer> status(AchievementState state) {
        ClientboundAchievementsScreenPacket screen = screenFor(state, "en");
        Map<String, Integer> status = new HashMap<>();
        status.put("score", screen.score());
        status.put("levels", screen.earnedLevels());
        return status;
    }
}
