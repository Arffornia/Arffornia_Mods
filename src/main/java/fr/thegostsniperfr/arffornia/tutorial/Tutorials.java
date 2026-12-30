package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.shop.PendingReward;
import fr.thegostsniperfr.arffornia.shop.RewardDelivery;
import fr.thegostsniperfr.arffornia.shop.RewardEntry;
import fr.thegostsniperfr.arffornia.trigger.Conditions;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The tutorial engine of spec 023: starts, resumes and ends sessions, completes steps on triggers from the
 * {@link TriggerBus}, shows tips, grants rewards once and keeps the {@code arffornia:tutorials} attachment. The server
 * decides when a step is done; client reports only pace a tutorial. Server thread only.
 */
public final class Tutorials {
    private static final int AREA_CHECK_TICKS = 5;
    /** A rebuild pastes a whole plot in one tick: once every 3 s per session at most. */
    public static final int REBUILD_COOLDOWN_TICKS = 60;
    /** The only block recorded per team: one Space Elevator per team is enough (spec 023). */
    static final String SPACE_ELEVATOR = Arffornia.MODID + ":space_elevator";

    private static final Map<UUID, TutorialSession> SESSIONS = new HashMap<>();
    private static final List<TutorialHooks> HOOKS = new CopyOnWriteArrayList<>();
    private static volatile Set<String> listened = Set.of();
    private static TutorialSpaces spaces = TutorialSpaces.NONE;
    private static long ticks;
    /** The step a player is skipping, so the solution that completes it still counts as a skip. */
    @Nullable
    private static TutorialSession skipping;
    private static int skippingIndex = -1;
    /** The session whose plot is being brought back to an earlier step: the triggers its replay fires are not answers. */
    @Nullable
    private static TutorialSession rebuilding;

    /** The engine's subscription to the {@link TriggerBus}. */
    public static final TriggerBus.Listener LISTENER = new TriggerBus.Listener() {
        @Override
        public boolean listens(String trigger) {
            return listened.contains(trigger);
        }

        @Override
        public void on(ServerPlayer player, TriggerEvent event) {
            onTrigger(player, event, false);
        }
    };

    public static final CompleteWhen.Tags TAGS = (kind, id, tag) -> {
        ResourceLocation itemId = ResourceLocation.tryParse(id);
        ResourceLocation tagId = ResourceLocation.tryParse(tag);
        if (itemId == null || tagId == null) {
            return false;
        }
        return "item".equals(kind)
                ? BuiltInRegistries.ITEM.getHolder(itemId).map(h -> h.is(TagKey.create(Registries.ITEM, tagId))).orElse(false)
                : BuiltInRegistries.BLOCK.getHolder(itemId).map(h -> h.is(TagKey.create(Registries.BLOCK, tagId))).orElse(false);
    };

    /** What a step back or a restart did. */
    public enum Rewind {
        /** The session is on the step it went back to. */
        DONE,
        /** Nothing to go back to: on the first step, or every earlier step is already done in the world. */
        NOTHING_BEFORE,
        /** A step back or a restart ran less than {@link #REBUILD_COOLDOWN_TICKS} ago. */
        TOO_SOON,
        /** In a plot, only the party leader rebuilds it for everyone ({@link TutorialSession#leader}). */
        NOT_LEADER,
        /** The player plays no tutorial. */
        NO_SESSION
    }

    public enum Outcome {
        STARTED,
        RESUMED,
        QUEUED,
        ALREADY_IN,
        UNKNOWN,
        NOT_ALLOWED,
        TIPS,
        NO_SPACE
    }

    /** What a begin did; {@code detail} is the queue position or the refusal. */
    public record Begin(Outcome outcome, String detail) {
    }

    private Tutorials() {
    }

    // ------------------------------------------------------------------ wiring

    public static void addHooks(TutorialHooks hooks) {
        if (!HOOKS.contains(hooks)) {
            HOOKS.add(hooks);
        }
    }

    public static void removeHooks(TutorialHooks hooks) {
        HOOKS.remove(hooks);
    }

    public static List<TutorialHooks> hooks() {
        return HOOKS;
    }

    public static void useSpaces(TutorialSpaces tutorialSpaces) {
        spaces = tutorialSpaces;
    }

    static TutorialSpaces spaces() {
        return spaces;
    }

    /** Recomputes the triggers the tutorials listen to, after a reload or a test definition. */
    public static void onReload() {
        Set<String> triggers = new HashSet<>();
        for (TutorialDef def : TutorialRegistry.all()) {
            for (TutorialStep step : def.steps()) {
                if (TutorialFormat.TRIGGERS.get(step.completeWhen().trigger()).source() != TutorialFormat.Source.TICK) {
                    triggers.add(step.completeWhen().trigger());
                }
            }
        }
        listened = Set.copyOf(triggers);
    }

    // ------------------------------------------------------------------ queries

    public static Optional<TutorialSession> sessionOf(UUID player) {
        return Optional.ofNullable(SESSIONS.get(player));
    }

    /** Distinct live sessions. */
    public static List<TutorialSession> sessions() {
        return List.copyOf(new LinkedHashSet<>(SESSIONS.values()));
    }

    public static TutorialProgress progress(ServerPlayer player, ResourceLocation id) {
        return player.getData(ModAttachments.TUTORIALS).progress(id.toString());
    }

    private static void setProgress(ServerPlayer player, TutorialDef def, TutorialProgress progress) {
        player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).with(def.key(), progress));
    }

    // ------------------------------------------------------------------ begin, join, leave

    /**
     * Starts, resumes or replays a tutorial for a player ({@code /tutorial begin}, the gate, the welcome card). A player
     * in another tutorial leaves it first (paused). {@code entry} names where it was started from, for telemetry.
     */
    public static Begin begin(ServerPlayer player, ResourceLocation id, String entry) {
        Optional<TutorialDef> found = TutorialRegistry.get(id);
        if (found.isEmpty()) {
            return new Begin(Outcome.UNKNOWN, id.toString());
        }
        TutorialDef def = found.get();
        if (def.space().type() == TutorialSpace.Type.TIPS) {
            return new Begin(Outcome.TIPS, id.toString());
        }
        TutorialSession current = SESSIONS.get(player.getUUID());
        if (current != null && current.def().id().equals(id)) {
            return new Begin(Outcome.ALREADY_IN, id.toString());
        }
        if (!Conditions.all(def.requires(), def.key(), context(player))) {
            return new Begin(Outcome.NOT_ALLOWED, id.toString());
        }
        long now = System.currentTimeMillis();
        TutorialProgress before = progress(player, id);
        boolean resume = before.status() == TutorialStatus.PAUSED || before.status() == TutorialStatus.IN_PROGRESS;
        TutorialProgress next = before.begin(def.version(), def.steps().getFirst().id(), now);
        int index = resume ? Math.max(0, def.indexOf(next.step())) : 0;

        TutorialSession session = new TutorialSession(def, player, entry, now);
        if (def.space().isInstanced()) {
            if (current != null && current.def().space().isInstanced()) {
                leave(player, TutorialHooks.LeaveReason.REPLACED);
            }
            TutorialSpaces.Entry opened = spaces.open(session, player);
            switch (opened) {
                case TutorialSpaces.Entry.Entered entered -> session.plot(entered.plot());
                case TutorialSpaces.Entry.Queued queued -> {
                    return new Begin(Outcome.QUEUED, Integer.toString(queued.position()));
                }
                case TutorialSpaces.Entry.Refused refused -> {
                    return new Begin(Outcome.NO_SPACE, refused.reason());
                }
            }
        }
        if (SESSIONS.containsKey(player.getUUID())) {
            leave(player, TutorialHooks.LeaveReason.REPLACED, def.space().isInstanced());
        }
        setProgress(player, def, next.atStep(def.steps().get(index).id()));
        SESSIONS.put(player.getUUID(), session);
        Progressions.sendCachedState(player);
        HOOKS.forEach(h -> h.started(session, player, resume));
        // Outside a plot, a replayed step would act on the team's real progression.
        if (resume && inPlot(session, player)) {
            replayTo(session, player, List.of(player), index);
        }
        enterStep(session, index, player.server);
        return new Begin(resume ? Outcome.RESUMED : Outcome.STARTED, id.toString());
    }

    /** Adds a friend to a running instanced session ({@code /tutorial invite}); false when it is full or not a plot. */
    public static boolean join(ServerPlayer friend, TutorialSession session) {
        TutorialDef def = session.def();
        if (session.ended() || !def.space().isInstanced() || session.partySize() >= def.space().partyMax() || session.isMember(friend.getUUID())) {
            return false;
        }
        if (SESSIONS.containsKey(friend.getUUID())) {
            leave(friend, TutorialHooks.LeaveReason.REPLACED, true);
        }
        if (!spaces.join(session, friend)) {
            return false;
        }
        session.add(friend);
        SESSIONS.put(friend.getUUID(), session);
        Progressions.sendCachedState(friend);
        TutorialProgress next = progress(friend, def.id()).begin(def.version(), def.steps().getFirst().id(), System.currentTimeMillis());
        setProgress(friend, def, next.atStep(session.step().id()));
        HOOKS.forEach(h -> h.started(session, friend, false));
        TutorialActions.run(session.step().onEnter(), session, List.of(friend));
        TutorialRoute.show(session, List.of(friend), friend.server);
        HOOKS.forEach(h -> h.stepEntered(session, friend, session.step()));
        HOOKS.forEach(h -> h.membersChanged(session));
        return true;
    }

    /**
     * Takes a player out of their session: {@code /tutorial leave}, a disconnect, a server stop, skip tutorial. The
     * tutorial is paused (skipped for {@link TutorialHooks.LeaveReason#SKIP_TUTORIAL}); a world tutorial left by a
     * disconnect stays in progress and resumes at the next login. Leaving a plot for home resumes the world tutorial
     * the plot interrupted.
     */
    public static boolean leave(ServerPlayer player, TutorialHooks.LeaveReason reason) {
        return leave(player, reason, false);
    }

    /** {@code forPlot}: a world tutorial stays in progress while a plot runs, and resumes when the player is home. */
    private static boolean leave(ServerPlayer player, TutorialHooks.LeaveReason reason, boolean forPlot) {
        TutorialSession session = SESSIONS.remove(player.getUUID());
        if (session == null) {
            return false;
        }
        session.remove(player.getUUID());
        TutorialDef def = session.def();
        TutorialProgress progress = progress(player, def.id());
        boolean keepRunning = !def.space().isInstanced()
                && (forPlot || reason == TutorialHooks.LeaveReason.DISCONNECT || reason == TutorialHooks.LeaveReason.SERVER_STOP);
        if (reason == TutorialHooks.LeaveReason.SKIP_TUTORIAL) {
            setProgress(player, def, progress.skipped());
        } else if (!keepRunning) {
            setProgress(player, def, progress.paused());
        }
        boolean offline = reason == TutorialHooks.LeaveReason.DISCONNECT || reason == TutorialHooks.LeaveReason.SERVER_STOP;
        if (def.space().isInstanced()) {
            spaces.exit(session, player, !offline);
        }
        HOOKS.forEach(h -> h.left(def, player, session.step().id(), reason));
        if (session.memberIds().isEmpty() && !session.ended()) {
            session.end();
            if (def.space().isInstanced()) {
                spaces.close(session, offline);
            }
        } else if (!session.ended()) {
            if (session.plot() != null) {
                session.stock.refill(session.plot().level(), session.online(player.server));
            }
            HOOKS.forEach(h -> h.membersChanged(session));
        }
        if (def.space().isInstanced() && (reason == TutorialHooks.LeaveReason.LEAVE || reason == TutorialHooks.LeaveReason.SKIP_TUTORIAL)) {
            resumeWorldTutorial(player);
        }
        return true;
    }

    private static void resumeWorldTutorial(ServerPlayer player) {
        if (SESSIONS.containsKey(player.getUUID())) {
            return;
        }
        for (Map.Entry<String, TutorialProgress> entry : player.getData(ModAttachments.TUTORIALS).tutorials().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            if (entry.getValue().status() == TutorialStatus.IN_PROGRESS && id != null
                    && TutorialRegistry.get(id).filter(def -> def.space().type() == TutorialSpace.Type.WORLD).isPresent()) {
                begin(player, id, "plot");
                return;
            }
        }
    }

    /** Skip all, from the menu: the player's tutorial is marked skipped, whether it runs or is paused. */
    public static boolean skipTutorial(ServerPlayer player, ResourceLocation id) {
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session != null && session.def().id().equals(id)) {
            return leave(player, TutorialHooks.LeaveReason.SKIP_TUTORIAL);
        }
        TutorialProgress progress = progress(player, id);
        TutorialProgress skipped = progress.skipped();
        if (skipped == progress) {
            return false;
        }
        TutorialRegistry.get(id).ifPresent(def -> setProgress(player, def, skipped));
        return TutorialRegistry.get(id).isPresent();
    }

    /** The player does not want the lesson the goal line proposes: it stays in the menu, never opened or not. */
    static void putOff(ServerPlayer player, ResourceLocation id) {
        TutorialRegistry.get(id).ifPresent(def -> setProgress(player, def, progress(player, id).putOff()));
    }

    /**
     * {@code /tutorial skip}, the held hint key, the menu: the current step is done for the party with its effect (its
     * solution is played for the player, see {@link TutorialBot#playForSkip}), and its {@code on_complete} actions run.
     */
    public static boolean skipStep(ServerPlayer player) {
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.ended()) {
            return false;
        }
        int index = session.stepIndex();
        skipping = session;
        skippingIndex = index;
        try {
            TutorialBot.playForSkip(player, session);
            if (!session.ended() && session.stepIndex() == index) {
                completeStep(session, true, player.server);
            }
        } finally {
            skipping = null;
        }
        return true;
    }

    /**
     * Previous step, from the menu or the pause screen. The rule (spec 023, no dead end) is that the step gone back to
     * can be done again, and nothing is given or completed twice:
     * <ul>
     *   <li>in a plot (a sandbox, the inventory goes back on the way out) the plot is pasted again and the steps before
     *       the target replay their solutions and the actions that build the factory or hand out tools
     *       ({@link TutorialFormat#REPLAYED_ON_REBUILD}), with triggers ignored; then the target step starts with its
     *       {@code on_enter}. The world is exactly what a player who just finished the step before would have;</li>
     *   <li>in the real world nothing is undone and no solution runs: the target is the nearest earlier step whose
     *       {@code skip_if} does not already hold (a step whose goal the world still shows, like a placed Space
     *       Elevator, is passed over), and it starts again with its {@code on_enter}. World tutorials cannot give items
     *       ({@code give} is plot-only) and their rewards are granted once ({@code rewarded}), so a step back never
     *       gives twice; a real milestone is completed only by a delivery, never by a step back.</li>
     * </ul>
     */
    public static Rewind previousStep(ServerPlayer player) {
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.ended()) {
            return Rewind.NO_SESSION;
        }
        int index = session.stepIndex();
        if (index == 0) {
            return Rewind.NOTHING_BEFORE;
        }
        if (inPlot(session, player) && !session.isLeader(player)) {
            return Rewind.NOT_LEADER;
        }
        if (tooSoon(session)) {
            return Rewind.TOO_SOON;
        }
        if (inPlot(session, player)) {
            return rebuildTo(session, player, index - 1) ? Rewind.DONE : Rewind.NOTHING_BEFORE;
        }
        for (int target = index - 1; target >= 0; target--) {
            TutorialStep step = session.def().steps().get(target);
            if (step.skipIf().isEmpty() || !Conditions.all(step.skipIf(), session.def().key(), context(player))) {
                session.rebuiltAt = ticks;
                rewound(session, index, target, player.server);
                return Rewind.DONE;
            }
        }
        return Rewind.NOTHING_BEFORE;
    }

    /**
     * Restart from the beginning: in a plot, the plot is pasted again and the first step starts, as on entry; in the
     * real world the first step starts and every step whose {@code skip_if} already holds passes by itself, so the
     * player lands on the first step left to do. Rewards stay granted once.
     */
    public static Rewind restart(ServerPlayer player) {
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.ended()) {
            return Rewind.NO_SESSION;
        }
        if (inPlot(session, player) && !session.isLeader(player)) {
            return Rewind.NOT_LEADER;
        }
        if (tooSoon(session)) {
            return Rewind.TOO_SOON;
        }
        if (inPlot(session, player)) {
            return rebuildTo(session, player, 0) ? Rewind.DONE : Rewind.NOTHING_BEFORE;
        }
        session.rebuiltAt = ticks;
        rewound(session, session.stepIndex(), 0, player.server);
        return Rewind.DONE;
    }

    /** Every step back and restart, in a plot or in the world, waits out the same cool-down. */
    private static boolean tooSoon(TutorialSession session) {
        return ticks - session.rebuiltAt < REBUILD_COOLDOWN_TICKS;
    }

    static boolean inPlot(TutorialSession session, ServerPlayer player) {
        return session.plot() != null && TutorialDimension.isIn(player);
    }

    private static boolean rebuildTo(TutorialSession session, ServerPlayer player, int target) {
        int from = session.stepIndex();
        List<ServerPlayer> members = session.online(player.server);
        if (!spaces.rebuild(session, members)) {
            return false;
        }
        session.rebuiltAt = ticks;
        session.resetSandbox();
        TutorialSandbox.sync(session, player.server);
        replayTo(session, player, members, target);
        rewound(session, from, target, player.server);
        return true;
    }

    /** Brings a fresh plot to where a player who just finished the step before {@code target} would have it. */
    private static void replayTo(TutorialSession session, ServerPlayer player, List<ServerPlayer> members, int target) {
        rebuilding = session;
        try {
            for (int done = 0; done < target; done++) {
                TutorialStep step = session.def().steps().get(done);
                session.moveTo(done, ticks, System.currentTimeMillis());
                emptyStock(session);
                TutorialActions.run(step.onEnter(), session, members, TutorialFormat.REPLAYED_ON_REBUILD);
                TutorialBot.replay(player, session, step);
                TutorialActions.run(step.onComplete(), session, members, TutorialFormat.REPLAYED_ON_REBUILD);
            }
            PlotMarkers.markReplayedMachines(session.plot().level(), session.origin(), PlotAllocator.MAX_SIZE);
        } finally {
            rebuilding = null;
        }
    }

    private static void rewound(TutorialSession session, int from, int target, MinecraftServer server) {
        HOOKS.forEach(h -> h.rewound(session, from, target));
        enterStep(session, target, server);
    }

    /** {@code /tutorial admin goto}: jumps the player's session to a step, without running the steps in between. */
    public static boolean goTo(ServerPlayer player, String stepId) {
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.ended() || session.def().indexOf(stepId) < 0) {
            return false;
        }
        enterStep(session, session.def().indexOf(stepId), player.server);
        return true;
    }

    // ------------------------------------------------------------------ steps

    /** What the step before left in the workshop barrel is not this step's. A friend who joins adds to it instead. */
    private static void emptyStock(TutorialSession session) {
        if (session.plot() != null) {
            session.stock.empty(session.plot().level());
        }
    }

    private static void enterStep(TutorialSession session, int index, MinecraftServer server) {
        session.moveTo(index, ticks, System.currentTimeMillis());
        TutorialStep step = session.step();
        List<ServerPlayer> members = session.online(server);
        if (step.checkpoint()) {
            members.forEach(member -> setProgress(member, session.def(), progress(member, session.def().id()).atStep(step.id())));
        }
        emptyStock(session);
        TutorialActions.run(step.onEnter(), session, members);
        TutorialRoute.show(session, members, server);
        members.forEach(member -> HOOKS.forEach(h -> h.stepEntered(session, member, step)));
        if (session.stepIndex() == index && !session.ended() && isAlreadyDone(session, server, true)) {
            completeStep(session, false, server);
        }
    }

    private static boolean isAlreadyDone(TutorialSession session, MinecraftServer server, boolean countsHeldItems) {
        TutorialStep step = session.step();
        return !step.skipIf().isEmpty()
                && session.online(server).stream().anyMatch(member -> Conditions.all(step.skipIf(), session.def().key(), context(member, countsHeldItems)));
    }

    private static void completeStep(TutorialSession session, boolean skipped, MinecraftServer server) {
        if (session.ended()) {
            return;
        }
        TutorialStep step = session.step();
        int index = session.stepIndex();
        TutorialActions.run(step.onComplete(), session, session.online(server));
        long millis = System.currentTimeMillis() - session.stepStartedAt();
        boolean wasSkipped = skipped || session == skipping && index == skippingIndex;
        HOOKS.forEach(h -> h.stepDone(session, step, wasSkipped, millis));
        if (session.ended() || session.stepIndex() != index) {
            return;
        }
        if (index + 1 < session.def().steps().size()) {
            enterStep(session, index + 1, server);
        } else {
            finish(session, server);
        }
    }

    /**
     * The last step is done: every member goes home with their inventory first, then gets the rewards once (the flag
     * is written before the grant, so two members finishing in the same tick are each rewarded once).
     */
    private static void finish(TutorialSession session, MinecraftServer server) {
        session.end();
        TutorialDef def = session.def();
        List<ServerPlayer> members = session.online(server);
        int party = session.partySize();
        for (UUID member : session.memberIds()) {
            SESSIONS.remove(member, session);
        }
        if (def.space().isInstanced()) {
            members.forEach(member -> spaces.exit(session, member, true));
            spaces.close(session, false);
        }
        long now = System.currentTimeMillis();
        for (ServerPlayer member : members) {
            TutorialProgress done = progress(member, def.id()).completed(now);
            boolean grant = !done.rewarded() && !def.rewards().isEmpty();
            setProgress(member, def, grant ? done.withRewarded() : done);
            if (grant) {
                grantRewards(member, def);
            }
            TriggerBus.fire(member, TriggerEvent.of("tutorial_completed", Map.of("tutorial", def.key(), "party", party)));
            HOOKS.forEach(h -> h.completed(session, member, now - session.startedAt()));
            if (def.space().isInstanced()) {
                resumeWorldTutorial(member);
            }
        }
    }

    private static void grantRewards(ServerPlayer player, TutorialDef def) {
        RewardDelivery delivery = new RewardDelivery(player.server);
        List<RewardEntry> deliverable = new ArrayList<>();
        for (RewardEntry entry : def.rewards()) {
            String why = delivery.whyUndeliverable(entry);
            if (why == null) {
                deliverable.add(entry);
            } else {
                Arffornia.LOGGER.error("Tutorial {}: reward entry not granted to {}: {}", def.id(), player.getName().getString(), why);
            }
        }
        if (!deliverable.isEmpty()) {
            delivery.deliver(player, new PendingReward(0, "tutorial " + def.id(), List.copyOf(deliverable)));
        }
    }

    // ------------------------------------------------------------------ triggers

    /**
     * A trigger for a player: completes the current step of their session when it matches, and shows the tips it
     * fires. {@code fromClient} marks a client report: it may only complete a step, or show a tip, waiting on a client trigger.
     */
    public static void onTrigger(ServerPlayer player, TriggerEvent event, boolean fromClient) {
        TutorialFormat.Trigger type = TutorialFormat.TRIGGERS.get(event.trigger());
        if (type != null && fromClient != (type.source() == TutorialFormat.Source.CLIENT)) {
            return;
        }
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session != null && !session.ended() && session != rebuilding) {
            CompleteWhen when = session.step().completeWhen();
            if (when.matches(event, TAGS) && when.isAt(event, session.origin())
                    && Conditions.all(when.conditions(), session.def().key(), context(player))) {
                session.launcher = session == skipping ? null : player;
                try {
                    completeStep(session, false, player.server);
                } finally {
                    session.launcher = null;
                }
            }
        }
        if (spaces.allowsTips(player)) {
            tips(player, event);
        }
    }

    /** A client report ({@code screen_opened}, {@code cinematic_done}, {@code confirm}), after its payload was checked. */
    public static void clientReport(ServerPlayer player, TriggerEvent event) {
        onTrigger(player, event, true);
    }

    private static void tips(ServerPlayer player, TriggerEvent event) {
        long now = System.currentTimeMillis();
        for (TutorialDef def : TutorialRegistry.all()) {
            if (def.space().type() != TutorialSpace.Type.TIPS) {
                continue;
            }
            for (TutorialStep tip : def.steps()) {
                CompleteWhen when = tip.completeWhen();
                if (!when.trigger().equals(event.trigger())) {
                    continue;
                }
                TutorialState state = player.getData(ModAttachments.TUTORIALS);
                String key = def.key() + "/" + tip.id();
                if (state.tipSeen(key) || !state.categoryOn(tip.category()) || !TipPacing.mayShow(tip.priority(), state.lastTipAt(), now)
                        || !when.matches(event, TAGS) || !Conditions.all(when.conditions(), def.key(), context(player))
                        || !Conditions.all(def.requires(), def.key(), context(player))) {
                    continue;
                }
                player.setData(ModAttachments.TUTORIALS, state.withTipShown(key, now));
                TutorialActions.run(tip.onComplete(), null, List.of(player));
                HOOKS.forEach(h -> h.tipShown(player, def, tip));
            }
        }
    }

    /** Areas and timers: what no event says. */
    public static void tick(MinecraftServer server) {
        ticks++;
        if (ticks % AREA_CHECK_TICKS != 0) {
            return;
        }
        for (TutorialSession session : sessions()) {
            if (session.ended()) {
                continue;
            }
            // In the world a teammate can do the step, and what they did fires no trigger for this player.
            // Held items do not count: they come from a chest or a friend, not from the step.
            if (session.plot() == null && isAlreadyDone(session, server, false)) {
                completeStep(session, false, server);
                continue;
            }
            TutorialRoute.follow(session, server);
            CompleteWhen when = session.step().completeWhen();
            if (when.isWait()) {
                if (ticks - session.stepStartedTick() >= when.waitTicks()) {
                    completeStep(session, false, server);
                }
            } else if (when.isArea()) {
                for (ServerPlayer member : session.online(server)) {
                    if (when.inArea(member.getX(), member.getY(), member.getZ(), session.origin())
                            && Conditions.all(when.conditions(), session.def().key(), context(member))) {
                        completeStep(session, false, server);
                        break;
                    }
                }
            } else if (when.isHeld() && session.online(server).stream()
                    .anyMatch(member -> when.isHeldBy(context(member)) && Conditions.all(when.conditions(), session.def().key(), context(member)))) {
                completeStep(session, false, server);
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    /** A world tutorial left in progress by a disconnect resumes; an instanced one is paused, to resume from the menu. */
    public static void onLogin(ServerPlayer player) {
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        for (Map.Entry<String, TutorialProgress> entry : state.tutorials().entrySet()) {
            if (entry.getValue().status() != TutorialStatus.IN_PROGRESS) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            Optional<TutorialDef> def = id == null ? Optional.empty() : TutorialRegistry.get(id);
            if (def.isPresent() && def.get().space().type() == TutorialSpace.Type.WORLD && !SESSIONS.containsKey(player.getUUID())) {
                begin(player, id, "login");
            } else {
                player.setData(ModAttachments.TUTORIALS, player.getData(ModAttachments.TUTORIALS).with(entry.getKey(), entry.getValue().paused()));
            }
        }
    }

    public static void onLogout(ServerPlayer player) {
        leave(player, TutorialHooks.LeaveReason.DISCONNECT);
    }

    /** Every session ends before the players are saved, so nobody is saved inside a plot. */
    public static void onServerStopping(MinecraftServer server) {
        for (TutorialSession session : sessions()) {
            for (ServerPlayer member : session.online(server)) {
                leave(member, TutorialHooks.LeaveReason.SERVER_STOP);
            }
        }
        SESSIONS.clear();
    }

    // ------------------------------------------------------------------ conditions

    /** What the conditions of a tutorial or a path quest can ask about a player. */
    public static Conditions.Context context(ServerPlayer player) {
        return context(player, true);
    }

    private static Conditions.Context context(ServerPlayer player, boolean countsHeldItems) {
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
                BlockPos origin = player.blockPosition();
                int r = Math.min(Math.max(radius, 1), 16);
                for (BlockPos pos : below ? BlockPos.betweenClosed(origin.below(r), origin.below())
                        : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
                    if (BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(pos).getBlock()).toString().equals(block)) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public boolean inTeam() {
                return ModList.get().isLoaded("ftbteams") && FTBTeamsParty.of(player.getUUID()).isPresent();
            }

            @Override
            public int stage() {
                return Progressions.find(player.server, Progressions.activeProgressionOf(player)).map(s -> Math.max(1, s.openStage())).orElse(1);
            }

            @Override
            @SuppressWarnings("unchecked")
            public boolean hasPermission(String node) {
                for (PermissionNode<?> registered : PermissionAPI.getRegisteredNodes()) {
                    if (registered.getNodeName().equals(node) && registered.getType() == PermissionTypes.BOOLEAN) {
                        return PermissionAPI.getPermission(player, (PermissionNode<Boolean>) registered);
                    }
                }
                return false;
            }

            @Override
            public boolean firstOnServer(String achievementId) {
                return false;
            }

            @Override
            public int itemCount(String item) {
                return !countsHeldItems ? 0 : HeldItems.count(player, stack -> {
                    String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    return item.startsWith("#") ? TAGS.contains("item", id, item.substring(1)) : id.equals(item);
                });
            }

            @Override
            public boolean hasIngredients(String item) {
                return HeldItems.coversRecipe(player, ResourceLocation.parse(item));
            }

            @Override
            public boolean hasDelivery(String milestoneKey) {
                return HeldItems.coversDelivery(player, milestoneKey);
            }

            @Override
            public boolean hasTakenStock() {
                return sessionOf(player.getUUID()).filter(session -> session.plot() != null).map(session -> session.stock.isTaken(session.plot().level())).orElse(false);
            }

            @Override
            public boolean hasTarget(String milestoneKey) {
                Optional<TutorialSession> plot = TutorialSandbox.idOf(player).flatMap(TutorialSandbox::sessionOf);
                if (plot.isPresent()) {
                    return milestoneKey.equals(plot.get().sandboxTarget());
                }
                return Progressions.find(player.server, Progressions.activeProgressionOf(player))
                        .map(s -> s.hasOpenTarget() && milestoneKey.equals(s.targetKey())).orElse(false);
            }

            @Override
            public String tutorialStatus(String tutorialId) {
                return player.getData(ModAttachments.TUTORIALS).progress(tutorialId).status().getSerializedName();
            }

            @Override
            public boolean teamHasBlock(String block, int minPhase) {
                return SPACE_ELEVATOR.equals(block)
                        && PlacedElevators.get(player.server).phaseOf(player.getData(ModAttachments.ACTIVE_PROGRESSION)) >= minPhase;
            }

            @Override
            public boolean teamHasMilestone(String milestoneKey) {
                return Progressions.find(player.server, Progressions.activeProgressionOf(player))
                        .map(s -> s.completedKeys().contains(milestoneKey)).orElse(false);
            }
        };
    }

    /** For GameTests: forgets a player's session as a crash would, without touching the player. */
    public static void forgetForTests(UUID player) {
        SESSIONS.remove(player);
    }

    /** For GameTests: forgets every session without touching players. */
    public static void resetForTests() {
        SESSIONS.clear();
    }
}
