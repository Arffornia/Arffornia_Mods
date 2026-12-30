package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonObject;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket.Card;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.help.NextSteps;
import fr.thegostsniperfr.arffornia.network.ClientboundAfterTourPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundNextStepsPacket;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.TargetNameSync;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialTelemetry;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The client side of spec 023 seen from the server (work item 5): the HUD tracker, the client actions, the welcome
 * card, the queue and room cards, the resume offer and the tutorial menu, and the player's answers to them. Server
 * thread only.
 */
public final class TutorialUi implements TutorialHooks {
    public static final TutorialUi INSTANCE = new TutorialUi();
    public static final ResourceLocation NEW_PLAYER = PlotAllocator.WARM_TUTORIAL;
    /** The lesson that links a Smelter to an Assembler, in a plot, then the same line at home. */
    public static final ResourceLocation FIRST_LINE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "first_line");
    public static final ResourceLocation FIRST_LINE_HOME = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "first_line_home");
    private static final String FIRST_POWER = "tutorial/first_power";
    /** What only a Smelter linked to an Assembler makes. */
    private static final String LINE_PART = Arffornia.MODID + ":tarred_plank";
    public static final ResourceLocation FIRST_STEPS = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "first_steps");
    /** The Tutorial chip stays until the player starts a tutorial or closes it. */
    public static final long CHIP_UNTIL_CLOSED = Long.MAX_VALUE;
    /** {@code welcome_choice} once the card was sent and not answered yet. */
    public static final String WELCOME_SHOWN = "shown";
    public static final Set<String> WELCOME_CHOICES = Set.of("tour", "rules", "friend", "build", "closed");
    public static final Set<String> MENU_TABS = Set.of("", "tutorials", "rules", "tips", "settings");
    /** About how long one tour holds a room, reset included, for the queue estimate. */
    private static final int TOUR_SECONDS = 250;
    /** The client waits for the game's loading screen, then up to 2.5 s for the world to mesh; its report ends the hiding sooner. */
    private static final float CINEMATIC_WARMUP_SECONDS = 10f;

    /** Players already told about the queue since they joined it: the rules page opens once. */
    private static final Set<UUID> QUEUE_NOTICED = new HashSet<>();

    /** When the film each player watches is over at the latest, in {@link Util#getMillis}: the client's report ends it sooner. */
    private static final Map<UUID, Long> WATCHING_UNTIL = new HashMap<>();

    /** A tour the player was in when they disconnected or the server stopped: offered again at login. */
    public record Interrupted(TutorialDef def, int step) {
    }

    private TutorialUi() {
    }

    public static void sendTo(ServerPlayer player, CustomPacketPayload packet) {
        send(player, packet);
    }

    /** The player launched the plot's rocket: their view goes to it, a teammate's stays where it is. */
    static void watchLaunch(ServerPlayer player) {
        send(player, new ClientboundTutorialActionPacket(ClientboundTutorialActionPacket.WATCH_LAUNCH, "{}", Optional.empty()));
    }

    /** A short notice card, for an answer that needs no choice. */
    public static void notice(ServerPlayer player, Component text) {
        send(player, new ClientboundTutorialCardPacket(Card.NOTICE, "", text, 0, 0));
    }

    private static void send(ServerPlayer player, CustomPacketPayload packet) {
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer) && player.connection != null && player.connection.hasChannel(packet)) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    private static String language(ServerPlayer player) {
        return player.clientInformation().language();
    }

    // ------------------------------------------------------------------ engine hooks

    @Override
    public void started(TutorialSession session, ServerPlayer player, boolean resumed) {
        send(player, new ClientboundTutorialActionPacket(ClientboundTutorialActionPacket.STEP_DONE, "{}", Optional.empty()));
        if (!session.def().id().equals(FIRST_STEPS)) {
            closeChip(player);
        }
        TargetNameSync.send(player);
        if (!resumed && session.stepIndex() == 0) {
            openingFilm(session, player);
        }
    }

    /**
     * The film before a player's first step, once. Only their client plays it and the session does not wait for its
     * end, so skipping it, losing it or leaving during it holds nobody back.
     */
    private static void openingFilm(TutorialSession session, ServerPlayer player) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        TutorialProgress progress = state.progress(session.def().key());
        if (!progress.filmShown() && playFilm(session, player)) {
            player.setData(ModAttachments.TUTORIALS, state.with(session.def().key(), progress.withFilmShown()));
        }
    }

    /** The tutorial's film on this player's screen; false without one, or outside the plot its shots look at. */
    private static boolean playFilm(TutorialSession session, ServerPlayer player) {
        TutorialAction film = session.def().preview();
        if (film == null || !Tutorials.inPlot(session, player)) {
            return false;
        }
        clientAction(player, film, session.origin());
        return true;
    }

    /** {@code first_steps} starts by itself after the card, so only a tutorial the player starts closes the chip. */
    private static void closeChip(ServerPlayer player) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        if (state.chipUntil() != 0) {
            player.setData(ModAttachments.TUTORIALS, state.withChipUntil(0));
            send(player, new ClientboundTutorialCardPacket(Card.CHIP, "", Component.empty(), 0, 0));
        }
    }

    @Override
    public void stepEntered(TutorialSession session, ServerPlayer player, TutorialStep step) {
        send(player, stepPacket(session, player));
    }

    /** The pause screen reads the leader from the last step packet, so every member gets a fresh one. */
    @Override
    public void membersChanged(TutorialSession session) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && !session.ended()) {
            session.online(server).forEach(member -> send(member, stepPacket(session, member)));
        }
    }

    @Override
    public void stepDone(TutorialSession session, TutorialStep step, boolean skipped, long millis) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            session.online(server).forEach(member -> send(member,
                    new ClientboundTutorialActionPacket(ClientboundTutorialActionPacket.STEP_DONE, "{}", Optional.empty())));
        }
    }

    @Override
    public void rewound(TutorialSession session, int from, int to) {
        stepDone(session, session.step(), false, 0);
    }

    @Override
    public void left(TutorialDef def, ServerPlayer player, String stepId, LeaveReason reason) {
        cinematicEnded(player);
        send(player, ClientboundTutorialStepPacket.HIDDEN);
        later(player, () -> TargetNameSync.send(player));
        if (def.id().equals(NEW_PLAYER) && (reason == LeaveReason.LEAVE || reason == LeaveReason.SKIP_TUTORIAL)) {
            later(player, () -> afterTour(player));
        }
    }

    @Override
    public void completed(TutorialSession session, ServerPlayer player, long millis) {
        cinematicEnded(player);
        send(player, ClientboundTutorialStepPacket.HIDDEN);
        if (session.def().id().equals(NEW_PLAYER)) {
            later(player, () -> afterTour(player));
        } else if (session.def().id().equals(FIRST_LINE) || session.def().id().equals(FIRST_STEPS)) {
            later(player, () -> startLineAtHome(player));
        }
        later(player, () -> TargetNameSync.send(player));
    }

    @Override
    public void clientAction(ServerPlayer player, @Nullable TutorialSession session, TutorialAction action) {
        clientAction(player, action, session == null ? null : session.origin() != null ? session.origin() : BlockPos.ZERO);
    }

    private static void clientAction(ServerPlayer player, TutorialAction action, @Nullable BlockPos origin) {
        float seconds = cinematicSeconds(action);
        if (seconds > 0 && isWatching(player.getUUID())) {
            return;
        }
        send(player, new ClientboundTutorialActionPacket(action.type(), action.args().toString(), Optional.ofNullable(origin)));
        if (seconds > 0) {
            float atMost = seconds + CINEMATIC_WARMUP_SECONDS;
            WATCHING_UNTIL.put(player.getUUID(), Util.getMillis() + (long) (atMost * 1000));
            hideBody(player, atMost);
        }
    }

    private static boolean isWatching(UUID player) {
        Long until = WATCHING_UNTIL.get(player);
        return until != null && Util.getMillis() < until;
    }

    /** How long a camera action keeps the player's view away from their body; 0 for any other action. */
    static float cinematicSeconds(TutorialAction action) {
        return switch (action.type()) {
            case "camera_path" -> action.args().has("seconds") ? Math.min(10f, action.args().get("seconds").getAsFloat()) : 8f;
            case "camera_tour" -> {
                float total = 0;
                for (var shot : action.args().getAsJsonArray("shots")) {
                    total += shot.getAsJsonObject().get("seconds").getAsFloat();
                }
                yield total;
            }
            default -> 0f;
        };
    }

    /**
     * While a player watches a cinematic their body stands where the camera ends: the players who can see it stop
     * drawing it, its name and its effect particles for that long, or until {@link #cinematicEnded}. No potion effect is
     * used, so nothing shows a swirl or reaches the server's effect rules. Everyone is told: a friend who just joined or
     * left the plot is not tracked by the others in that tick.
     */
    private static void hideBody(ServerPlayer player, float seconds) {
        JsonObject args = new JsonObject();
        args.addProperty("player", player.getUUID().toString());
        args.addProperty("seconds", seconds);
        PacketDistributor.sendToAllPlayers(
                new ClientboundTutorialActionPacket(ClientboundTutorialActionPacket.CINEMATIC_BODY, args.toString(), Optional.empty()));
    }

    /** The cinematic ended or was skipped: the body shows again for everyone. Without one, or past its time, nobody has it hidden. */
    public static void cinematicEnded(ServerPlayer player) {
        boolean wasWatching = isWatching(player.getUUID());
        WATCHING_UNTIL.remove(player.getUUID());
        if (wasWatching) {
            hideBody(player, 0);
        }
    }

    @Override
    public void queued(ServerPlayer player, TutorialDef def, int position) {
        if (position <= 0) {
            QUEUE_NOTICED.remove(player.getUUID());
            send(player, ClientboundTutorialCardPacket.of(Card.QUEUED));
            return;
        }
        int plots = PlotAllocator.current().map(p -> Math.max(1, p.plots().size())).orElse(1);
        int minutes = Math.max(1, (int) Math.ceil(position * (double) TOUR_SECONDS / plots / 60));
        send(player, new ClientboundTutorialCardPacket(Card.QUEUED, def.key(), def.title().render(language(player)), position, minutes));
        if (QUEUE_NOTICED.add(player.getUUID()) && position > 1) {
            send(player, ClientboundTutorialCardPacket.of(Card.OPEN_RULES));
            later(player, () -> startFirstSteps(player, "queue"));
        }
    }

    @Override
    public void roomReady(ServerPlayer player, TutorialDef def, int seconds) {
        send(player, new ClientboundTutorialCardPacket(Card.ROOM_READY, def.key(), def.title().render(language(player)), 0, seconds));
    }

    @Override
    public boolean openMenu(ServerPlayer player) {
        send(player, menuPacket(player, ""));
        return true;
    }

    /**
     * The title of the line lesson while the player should take it before anything else: First power is delivered, the
     * next goals ask for parts of two linked machines, and nothing else teaches that. Empty once it is finished or put
     * off, while a tutorial runs, or when the team already delivered such a part.
     */
    public static Optional<Component> dueLesson(ServerPlayer player) {
        TutorialStatus status = player.getData(ModAttachments.TUTORIALS).progress(FIRST_LINE.toString()).status();
        if (status == TutorialStatus.COMPLETED || status == TutorialStatus.SKIPPED || Tutorials.sessionOf(player.getUUID()).isPresent()) {
            return Optional.empty();
        }
        Set<String> done = Progressions.find(player.server, Progressions.activeProgressionOf(player)).map(ProgressionSnapshot::completedKeys).orElse(Set.of());
        Map<String, ProgressionModel.Rule> goals = ProgressionModels.current(player.server).milestones();
        boolean lineRan = done.stream().map(goals::get).anyMatch(goal -> goal != null && goal.deliver().containsKey(LINE_PART));
        return done.contains(FIRST_POWER) && !lineRan ? TutorialRegistry.get(FIRST_LINE).map(def -> def.title().render(language(player))) : Optional.empty();
    }

    private static void later(ServerPlayer player, Runnable task) {
        player.server.tell(new TickTask(player.server.getTickCount() + 1, () -> {
            if (!player.hasDisconnected()) {
                task.run();
            }
        }));
    }

    // ------------------------------------------------------------------ packets

    public static ClientboundTutorialStepPacket stepPacket(TutorialSession session, ServerPlayer player) {
        TutorialDef def = session.def();
        TutorialStep step = session.step();
        String language = language(player);
        return new ClientboundTutorialStepPacket(def.key(), def.title().render(language), session.stepIndex() + 1, def.steps().size(),
                step.objective().render(language), Optional.ofNullable(step.hint()).map(hint -> hint.render(language)),
                icon(step.onEnter(), "hud"), step.completeWhen().trigger(), def.space().isInstanced(), otherLeader(player));
    }

    /**
     * The member who leads the player's plot when it is someone else, by name: only they may rebuild it
     * ({@link Tutorials#previousStep}, {@link Tutorials#restart}). Empty when the player may, in or out of a plot.
     */
    static String otherLeader(ServerPlayer player) {
        return Tutorials.sessionOf(player.getUUID()).filter(session -> Tutorials.inPlot(session, player) && !session.isLeader(player))
                .flatMap(session -> session.leader(player.server)).map(leader -> leader.getGameProfile().getName()).orElse("");
    }

    /** The {@code icon} of the first action of this type that has one. */
    static ItemStack icon(List<TutorialAction> actions, String type) {
        for (TutorialAction action : actions) {
            if (action.type().equals(type) && action.args().has("icon")) {
                ResourceLocation id = ResourceLocation.tryParse(action.string("icon"));
                if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                    return new ItemStack(BuiltInRegistries.ITEM.get(id));
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack tutorialIcon(TutorialDef def) {
        for (TutorialStep step : def.steps()) {
            ItemStack icon = icon(step.onEnter(), "hud");
            if (!icon.isEmpty()) {
                return icon;
            }
        }
        return ItemStack.EMPTY;
    }

    public static ClientboundTutorialMenuPacket menuPacket(ServerPlayer player, String tab) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        String language = language(player);
        List<ClientboundTutorialMenuPacket.Row> rows = new ArrayList<>();
        Map<String, Boolean> categories = new LinkedHashMap<>();
        Map<String, TutorialDef> byKey = new LinkedHashMap<>();
        for (TutorialDef def : TutorialRegistry.all()) {
            byKey.put(def.key(), def);
            if (def.space().type() == TutorialSpace.Type.TIPS) {
                def.steps().forEach(tip -> categories.put(tip.category(), state.categoryOn(tip.category())));
                continue;
            }
            TutorialProgress progress = state.progress(def.key());
            int step = progress.step().isEmpty() ? 0 : def.indexOf(progress.step()) + 1;
            rows.add(new ClientboundTutorialMenuPacket.Row(def.key(), def.title().render(language), tutorialIcon(def), (float) def.minutes(),
                    progress.status().getSerializedName(), Math.max(0, step), def.steps().size(),
                    progress.status() == TutorialStatus.COMPLETED && progress.version() < def.version(), !def.space().isInstanced(),
                    def.preview() != null));
        }
        rows.sort((a, b) -> Boolean.compare(a.world(), b.world()));
        List<ClientboundTutorialMenuPacket.Tip> tips = new ArrayList<>();
        for (String key : state.tipsLog().reversed()) {
            int slash = key.lastIndexOf('/');
            TutorialDef def = slash < 0 ? null : byKey.get(key.substring(0, slash));
            int index = def == null ? -1 : def.indexOf(key.substring(slash + 1));
            if (index < 0) {
                continue;
            }
            TutorialStep tip = def.steps().get(index);
            ItemStack icon = icon(tip.onComplete(), "toast");
            tips.add(new ClientboundTutorialMenuPacket.Tip(icon.isEmpty() ? icon(tip.onComplete(), "hud") : icon, tip.objective().render(language),
                    tip.hint() == null ? Component.empty() : tip.hint().render(language), tip.category()));
        }
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
        return new ClientboundTutorialMenuPacket(rows, tips,
                categories.entrySet().stream().map(e -> new ClientboundTutorialMenuPacket.Category(e.getKey(), e.getValue())).toList(),
                session.map(s -> s.def().key()).orElse(""), session.map(s -> s.def().space().isInstanced()).orElse(false), tab, otherLeader(player));
    }

    /** False for a category no tip has. */
    private static boolean switchTips(ServerPlayer player, String category, boolean on) {
        if (menuPacket(player, "").categories().stream().noneMatch(c -> c.id().equals(category))) {
            return false;
        }
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withCategory(category, on));
        TutorialTelemetry.tipCategoryChanged(player, category, on);
        return true;
    }

    private static void notice(ServerPlayer player, Tutorials.Begin begin) {
        String key = switch (begin.outcome()) {
            case ALREADY_IN -> "gui.arffornia.tutorial.notice.already_in";
            case NOT_ALLOWED -> "gui.arffornia.tutorial.notice.not_allowed";
            case NO_SPACE -> "chat.arffornia.tutorial.no_space";
            case UNKNOWN, TIPS -> "gui.arffornia.tutorial.notice.unknown";
            case STARTED, RESUMED, QUEUED -> null;
        };
        if (key != null) {
            notice(player, ServerLang.translatable(key));
        }
    }

    // ------------------------------------------------------------------ login

    /** Before {@link Tutorials#onLogin} pauses it: the tour the player was playing when they went offline. */
    public static Optional<Interrupted> interrupted(ServerPlayer player) {
        for (Map.Entry<String, TutorialProgress> entry : player.getData(ModAttachments.TUTORIALS).tutorials().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            Optional<TutorialDef> def = id == null ? Optional.empty() : TutorialRegistry.get(id);
            if (entry.getValue().status() == TutorialStatus.IN_PROGRESS && def.isPresent() && def.get().space().isInstanced()) {
                return Optional.of(new Interrupted(def.get(), Math.max(0, def.get().indexOf(entry.getValue().step())) + 1));
            }
        }
        return Optional.empty();
    }

    static long playTicks(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
    }

    /** Whether the player answered the welcome card with something else than the tour. */
    public static boolean declinedTour(ServerPlayer player) {
        return Set.of("rules", "friend", "build").contains(player.getData(ModAttachments.TUTORIALS).welcomeChoice());
    }

    /** The welcome card on first join, the chip until a tutorial starts or the player closes it, the resume offer after a crash. */
    public static void onLogin(ServerPlayer player, Optional<Interrupted> interrupted) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        long played = playTicks(player);
        if (state.welcomeChoice().isEmpty()) {
            state = state.withWelcome(WELCOME_SHOWN, CHIP_UNTIL_CLOSED);
            player.setData(ModAttachments.TUTORIALS, state);
            send(player, ClientboundTutorialCardPacket.of(Card.WELCOME));
        }
        if (state.chipUntil() > played) {
            send(player, new ClientboundTutorialCardPacket(Card.CHIP, "", Component.empty(),
                    (int) Math.min(Integer.MAX_VALUE, (state.chipUntil() - played) / 20), 0));
        }
        interrupted.ifPresent(i -> send(player, new ClientboundTutorialCardPacket(Card.RESUME, i.def().key(), i.def().title().render(language(player)), i.step(), 0)));
    }

    /** {@code /tutorial welcome}: the welcome card again, without changing the recorded answer. */
    public static void showWelcome(ServerPlayer player) {
        send(player, ClientboundTutorialCardPacket.of(Card.WELCOME));
    }

    public static void onLogout(UUID player) {
        QUEUE_NOTICED.remove(player);
        PathMeeting.forget(player);
    }

    // ------------------------------------------------------------------ requests

    /** A player's answer from a card, the menu, a key, the chip or the pause screen; anything that does not fit their state is ignored. */
    public static void request(ServerPlayer player, Request request, String arg) {
        switch (request) {
            case WELCOME -> welcome(player, arg);
            case OPEN_MENU -> {
                if (MENU_TABS.contains(arg)) {
                    send(player, menuPacket(player, arg));
                }
            }
            case BEGIN -> {
                if (NEW_PLAYER.toString().equals(arg)) {
                    closeChip(player);
                    beginTour(player, "menu");
                } else {
                    playable(arg).ifPresentOrElse(def -> {
                        closeChip(player);
                        notice(player, Tutorials.begin(player, def.id(), "menu"));
                    }, () -> notice(player, ServerLang.translatable("gui.arffornia.tutorial.notice.unknown")));
                }
            }
            case SKIP_TUTORIAL -> playable(arg).ifPresent(def -> {
                Tutorials.skipTutorial(player, def.id());
                TargetNameSync.send(player);
                send(player, menuPacket(player, "tutorials"));
            });
            case LEAVE -> {
                if (!Tutorials.leave(player, LeaveReason.LEAVE)) {
                    PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(player.getUUID()));
                }
            }
            case SKIP_STEP -> Tutorials.skipStep(player);
            case TIPS_ON, TIPS_OFF -> {
                if (switchTips(player, arg, request == Request.TIPS_ON)) {
                    send(player, menuPacket(player, "settings"));
                }
            }
            case TIPS_KNOWN -> {
                if (switchTips(player, arg, false)) {
                    notice(player, ServerLang.translatable("gui.arffornia.tutorial.notice.tips_known", Component.keybind("key.arffornia.tutorial_menu")));
                }
            }
            case QUEUE_GO -> {
                if (!PlotAllocator.current().map(plots -> plots.accept(player)).orElse(false)) {
                    notice(player, ServerLang.translatable("chat.arffornia.tutorial.room_gone"));
                }
            }
            case QUEUE_LATER -> PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(player.getUUID()));
            case RESUME -> playable(arg).filter(def -> def.space().isInstanced()
                            && player.getData(ModAttachments.TUTORIALS).progress(def.key()).status() == TutorialStatus.PAUSED)
                    .ifPresent(def -> notice(player, Tutorials.begin(player, def.id(), "resume")));
            case CHIP_CLOSE -> player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withChipUntil(0));
            case FRIEND -> TutorialFriends.ask(player, arg);
            case FRIEND_ACCEPT, FRIEND_DECLINE -> TutorialFriends.answer(player, arg, request == Request.FRIEND_ACCEPT);
            case TELEPORT -> TutorialFriends.teleport(player, arg);
            case PREVIOUS_STEP -> {
                int before = Tutorials.sessionOf(player.getUUID()).map(TutorialSession::stepIndex).orElse(0);
                Tutorials.Rewind result = Tutorials.previousStep(player);
                if (result == Tutorials.Rewind.TOO_SOON) {
                    notice(player, ServerLang.translatable("gui.arffornia.tutorial.notice.rewind_too_soon"));
                } else if (result == Tutorials.Rewind.NOT_LEADER) {
                    notice(player, leaderOnly(player));
                } else if (result == Tutorials.Rewind.NOTHING_BEFORE && before > 0 && !TutorialDimension.isIn(player)) {
                    notice(player, ServerLang.translatable("gui.arffornia.tutorial.notice.no_previous"));
                }
            }
            case RESTART -> {
                Tutorials.Rewind result = Tutorials.restart(player);
                if (result == Tutorials.Rewind.TOO_SOON) {
                    notice(player, ServerLang.translatable("gui.arffornia.tutorial.notice.rewind_too_soon"));
                } else if (result == Tutorials.Rewind.NOT_LEADER) {
                    notice(player, leaderOnly(player));
                }
            }
            case LESSON_LATER -> {
                if (dueLesson(player).isPresent()) {
                    Tutorials.putOff(player, FIRST_LINE);
                    TargetNameSync.send(player);
                }
            }
            case PREVIEW -> Tutorials.sessionOf(player.getUUID()).ifPresent(session -> playFilm(session, player));
            case NEXT_STEPS -> nextSteps(player);
            case PATHS -> PathMeeting.open(player);
            case PATH_CHOICE -> PathMeeting.choose(player, arg);
        }
    }

    /** Answered at once, and again when the website then says the player already has a path: a slow website never delays help. */
    private static void nextSteps(ServerPlayer player) {
        send(player, new ClientboundNextStepsPacket(NextSteps.of(player), NextSteps.goalTitles(player)));
        if (PathMeeting.known(player).isEmpty()) {
            PathMeeting.refresh(player, () -> send(player, new ClientboundNextStepsPacket(NextSteps.of(player), NextSteps.goalTitles(player))));
        }
    }

    static Component leaderOnly(ServerPlayer player) {
        String leader = Tutorials.sessionOf(player.getUUID()).flatMap(session -> session.leader(player.server))
                .map(member -> member.getGameProfile().getName()).orElse("?");
        return ServerLang.translatable("gui.arffornia.tutorial.notice.rewind_leader_only", leader);
    }

    private static Optional<TutorialDef> playable(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty()
                : TutorialRegistry.get(location).filter(def -> def.space().type() != TutorialSpace.Type.TIPS);
    }

    /**
     * A choice of the welcome card, first shown on join or reopened from the menu. The first answer is the one recorded;
     * a later choice still does what it says.
     */
    private static void welcome(ServerPlayer player, String choice) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        boolean unanswered = WELCOME_SHOWN.equals(state.welcomeChoice());
        if (!WELCOME_CHOICES.contains(choice) || "closed".equals(choice) && !unanswered) {
            return;
        }
        if (unanswered || "closed".equals(state.welcomeChoice())) {
            player.setData(ModAttachments.TUTORIALS, state.withWelcome(choice, state.chipUntil()));
            TutorialTelemetry.welcomeChoice(player, choice);
        }
        switch (choice) {
            case "tour" -> beginTour(player, "card");
            case "build" -> player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS)
                    .withCategory("builder", true).withCategory("factory", false));
            default -> startFirstSteps(player, "card");
        }
    }

    /** Home from the tour, played, replayed or left: the four paths for who has none, over the first steps in the world; for the others, their next action. */
    private static void afterTour(ServerPlayer player) {
        startFirstSteps(player, "tour");
        PathMeeting.openIfNone(player, TutorialUi::sayNext);
    }

    /** Nothing while a tutorial runs: its step is on screen already. */
    private static void sayNext(ServerPlayer player) {
        if (Tutorials.sessionOf(player.getUUID()).isEmpty()) {
            send(player, new ClientboundAfterTourPacket(NextSteps.afterTour(player)));
        }
    }

    /** After the lesson, or after the first steps when they were still running then: one world tutorial at a time. */
    private static void startLineAtHome(ServerPlayer player) {
        if (Tutorials.progress(player, FIRST_LINE).status() == TutorialStatus.COMPLETED) {
            startOnce(player, FIRST_LINE_HOME, "lesson");
        }
    }

    /** The tour from the welcome card or the menu. */
    private static void beginTour(ServerPlayer player, String entry) {
        Tutorials.Begin begin = Tutorials.begin(player, NEW_PLAYER, entry);
        // The tour is refused at load when its content is missing (the mod without Create): never a dead end.
        if (begin.outcome() == Tutorials.Outcome.UNKNOWN) {
            if (!startFirstSteps(player, entry)) {
                notice(player, begin);
            }
        } else if (begin.outcome() != Tutorials.Outcome.QUEUED) {
            notice(player, begin);
        }
    }

    /** {@code first_steps} starts once: after the tour, the rules, a closed card or while waiting for a room. */
    static boolean startFirstSteps(ServerPlayer player, String entry) {
        return startOnce(player, FIRST_STEPS, entry);
    }

    /** Starts a world tutorial the player never met, unless another one runs; whether it now runs. */
    private static boolean startOnce(ServerPlayer player, ResourceLocation id, String entry) {
        if (TutorialRegistry.get(id).isEmpty() || Tutorials.sessionOf(player.getUUID()).isPresent()
                || player.getData(ModAttachments.TUTORIALS).progress(id.toString()).status() != TutorialStatus.NOT_STARTED) {
            return false;
        }
        Tutorials.Outcome outcome = Tutorials.begin(player, id, entry).outcome();
        return outcome == Tutorials.Outcome.STARTED || outcome == Tutorials.Outcome.RESUMED;
    }
}
