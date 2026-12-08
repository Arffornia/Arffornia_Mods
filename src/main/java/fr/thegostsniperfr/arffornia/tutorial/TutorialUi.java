package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket.Card;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.tutorial.telemetry.TutorialTelemetry;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.core.registries.BuiltInRegistries;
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
    public static final ResourceLocation FIRST_STEPS = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "first_steps");
    /** The Tutorial chip stays until the player starts a tutorial or closes it. */
    public static final long CHIP_UNTIL_CLOSED = Long.MAX_VALUE;
    /** {@code welcome_choice} once the card was sent and not answered yet. */
    public static final String WELCOME_SHOWN = "shown";
    public static final Set<String> WELCOME_CHOICES = Set.of("tour", "rules", "friend", "build", "closed");
    public static final Set<String> MENU_TABS = Set.of("", "start", "tutorials", "rules", "tips", "settings");
    /** About how long one tour holds a room, reset included, for the queue estimate. */
    private static final int TOUR_SECONDS = 250;

    /** Players already told about the queue since they joined it: the rules page opens once. */
    private static final Set<UUID> QUEUE_NOTICED = new HashSet<>();

    /** A tour the player was in when they disconnected or the server stopped: offered again at login. */
    public record Interrupted(TutorialDef def, int step) {
    }

    private TutorialUi() {
    }

    public static void sendTo(ServerPlayer player, CustomPacketPayload packet) {
        send(player, packet);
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

    @Override
    public void stepDone(TutorialSession session, TutorialStep step, boolean skipped, long millis) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            session.online(server).forEach(member -> send(member,
                    new ClientboundTutorialActionPacket(ClientboundTutorialActionPacket.STEP_DONE, "{}", Optional.empty())));
        }
    }

    @Override
    public void left(TutorialDef def, ServerPlayer player, String stepId, LeaveReason reason) {
        send(player, ClientboundTutorialStepPacket.HIDDEN);
        if (def.id().equals(NEW_PLAYER) && (reason == LeaveReason.LEAVE || reason == LeaveReason.SKIP_TUTORIAL)) {
            later(player, () -> startFirstSteps(player, "tour"));
        }
    }

    @Override
    public void completed(TutorialSession session, ServerPlayer player, long millis) {
        send(player, ClientboundTutorialStepPacket.HIDDEN);
        if (session.def().id().equals(NEW_PLAYER)) {
            later(player, () -> startFirstSteps(player, "tour"));
        }
    }

    @Override
    public void clientAction(ServerPlayer player, @Nullable TutorialSession session, TutorialAction action) {
        send(player, new ClientboundTutorialActionPacket(action.type(), action.args().toString(),
                Optional.ofNullable(session == null ? null : session.origin())));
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

    private static void later(ServerPlayer player, Runnable task) {
        player.server.tell(new TickTask(player.server.getTickCount() + 1, () -> {
            if (!player.hasDisconnected()) {
                task.run();
            }
        }));
    }

    // ------------------------------------------------------------------ packets

    static ClientboundTutorialStepPacket stepPacket(TutorialSession session, ServerPlayer player) {
        TutorialDef def = session.def();
        TutorialStep step = session.step();
        String language = language(player);
        return new ClientboundTutorialStepPacket(def.key(), def.title().render(language), session.stepIndex() + 1, def.steps().size(),
                step.objective().render(language), Optional.ofNullable(step.hint()).map(hint -> hint.render(language)),
                icon(step.onEnter(), "hud"), step.completeWhen().trigger(), def.space().isInstanced());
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
                    progress.status() == TutorialStatus.COMPLETED && progress.version() < def.version(), !def.space().isInstanced()));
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
                session.map(s -> s.def().key()).orElse(""), session.map(s -> s.def().space().isInstanced()).orElse(false), tab);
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

    public static void onLogout(UUID player) {
        QUEUE_NOTICED.remove(player);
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
            case BEGIN -> playable(arg).ifPresent(def -> {
                closeChip(player);
                notice(player, Tutorials.begin(player, def.id(), "menu"));
            });
            case SKIP_TUTORIAL -> playable(arg).ifPresent(def -> {
                Tutorials.skipTutorial(player, def.id());
                send(player, menuPacket(player, "tutorials"));
            });
            case LEAVE -> {
                if (!Tutorials.leave(player, LeaveReason.LEAVE)) {
                    PlotAllocator.current().ifPresent(plots -> plots.leaveQueue(player.getUUID()));
                }
            }
            case SKIP_STEP -> Tutorials.skipStep(player);
            case TIPS_ON, TIPS_OFF -> {
                if (menuPacket(player, "").categories().stream().anyMatch(c -> c.id().equals(arg))) {
                    player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).withCategory(arg, request == Request.TIPS_ON));
                    TutorialTelemetry.tipCategoryChanged(player, arg, request == Request.TIPS_ON);
                    send(player, menuPacket(player, "settings"));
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
        }
    }

    private static Optional<TutorialDef> playable(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty()
                : TutorialRegistry.get(location).filter(def -> def.space().type() != TutorialSpace.Type.TIPS);
    }

    /**
     * A choice of the welcome card, or of the menu's Start tab that repeats it. The first answer is the one recorded;
     * a later choice from the menu still does what it says.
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
            case "tour" -> {
                Tutorials.Begin begin = Tutorials.begin(player, NEW_PLAYER, "card");
                if (begin.outcome() != Tutorials.Outcome.QUEUED) {
                    notice(player, begin);
                }
            }
            case "build" -> player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS)
                    .withCategory("builder", true).withCategory("factory", false));
            default -> startFirstSteps(player, "card");
        }
    }

    /** {@code first_steps} starts once: after the tour, the rules, a closed card or while waiting for a room. */
    static void startFirstSteps(ServerPlayer player, String entry) {
        Optional<TutorialDef> def = TutorialRegistry.get(FIRST_STEPS);
        if (def.isEmpty() || Tutorials.sessionOf(player.getUUID()).isPresent()
                || player.getData(ModAttachments.TUTORIALS).progress(FIRST_STEPS.toString()).status() != TutorialStatus.NOT_STARTED) {
            return;
        }
        Tutorials.begin(player, FIRST_STEPS, entry);
    }
}
