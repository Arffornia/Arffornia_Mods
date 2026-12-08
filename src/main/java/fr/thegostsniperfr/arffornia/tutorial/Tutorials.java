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
        HOOKS.forEach(h -> h.started(session, player, resume));
        if (resume && def.space().isInstanced()) {
            for (int done = 0; done < index; done++) {
                TutorialActions.run(def.steps().get(done).onComplete(), session, List.of(player), true);
            }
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
        TutorialProgress next = progress(friend, def.id()).begin(def.version(), def.steps().getFirst().id(), System.currentTimeMillis());
        setProgress(friend, def, next.atStep(session.step().id()));
        HOOKS.forEach(h -> h.started(session, friend, false));
        TutorialActions.run(session.step().onEnter(), session, List.of(friend), false);
        HOOKS.forEach(h -> h.stepEntered(session, friend, session.step()));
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

    private static void enterStep(TutorialSession session, int index, MinecraftServer server) {
        session.moveTo(index, ticks, System.currentTimeMillis());
        TutorialStep step = session.step();
        List<ServerPlayer> members = session.online(server);
        if (step.checkpoint()) {
            members.forEach(member -> setProgress(member, session.def(), progress(member, session.def().id()).atStep(step.id())));
        }
        TutorialActions.run(step.onEnter(), session, members, false);
        members.forEach(member -> HOOKS.forEach(h -> h.stepEntered(session, member, step)));
        if (!step.skipIf().isEmpty() && session.stepIndex() == index && !session.ended()
                && members.stream().anyMatch(member -> Conditions.all(step.skipIf(), session.def().key(), context(member)))) {
            completeStep(session, false, server);
        }
    }

    private static void completeStep(TutorialSession session, boolean skipped, MinecraftServer server) {
        if (session.ended()) {
            return;
        }
        TutorialStep step = session.step();
        int index = session.stepIndex();
        TutorialActions.run(step.onComplete(), session, session.online(server), false);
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
     * fires. {@code fromClient} marks a client report: it may only complete a step waiting on a client trigger.
     */
    public static void onTrigger(ServerPlayer player, TriggerEvent event, boolean fromClient) {
        TutorialFormat.Trigger type = TutorialFormat.TRIGGERS.get(event.trigger());
        if (type != null && fromClient != (type.source() == TutorialFormat.Source.CLIENT)) {
            return;
        }
        TutorialSession session = SESSIONS.get(player.getUUID());
        if (session != null && !session.ended()) {
            CompleteWhen when = session.step().completeWhen();
            if (when.matches(event, TAGS) && Conditions.all(when.conditions(), session.def().key(), context(player))) {
                completeStep(session, false, player.server);
            }
        }
        if (!fromClient && spaces.allowsTips(player)) {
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
                TutorialActions.run(tip.onComplete(), null, List.of(player), false);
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

    static Conditions.Context context(ServerPlayer player) {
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
                int count = 0;
                for (ItemStack stack : player.getInventory().items) {
                    if (!stack.isEmpty() && (item.startsWith("#")
                            ? TAGS.contains("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), item.substring(1))
                            : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item))) {
                        count += stack.getCount();
                    }
                }
                return count;
            }

            @Override
            public String tutorialStatus(String tutorialId) {
                return player.getData(ModAttachments.TUTORIALS).progress(tutorialId).status().getSerializedName();
            }

            @Override
            public boolean teamHasBlock(String block) {
                return SPACE_ELEVATOR.equals(block)
                        && PlacedElevators.get(player.server).has(player.getData(ModAttachments.ACTIVE_PROGRESSION));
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
