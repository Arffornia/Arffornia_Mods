package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorGoals;
import fr.thegostsniperfr.arffornia.network.ClientboundProgressionStatePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTourGoalsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingGrids;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The sandbox progression of a plot (spec 023 D2): targeting and delivering inside the tutorial dimension go to the
 * session, never to the real progression or the website, and still fire the triggers the tutorial waits for. Each
 * session has a negative progression id that machines in its plot are linked to, so the Space Elevator
 * and multiblocks gate on the sandbox through the same {@code Progressions} paths as in the real world.
 */
public final class TutorialSandbox {
    /** Below every website id and below {@code NO_PROGRESSION}. */
    static final long FIRST_ID = -1000L;
    private static final AtomicLong NEXT = new AtomicLong(FIRST_ID);

    private TutorialSandbox() {
    }

    static long nextId() {
        return NEXT.getAndDecrement();
    }

    public static boolean isSandboxId(long progressionId) {
        return progressionId <= FIRST_ID;
    }

    public static boolean applies(ServerPlayer player) {
        return TutorialDimension.isIn(player);
    }

    /** The sandbox id of the player's plot session, when they are in one. */
    public static Optional<Long> idOf(ServerPlayer player) {
        if (!TutorialDimension.isIn(player)) {
            return Optional.empty();
        }
        return Tutorials.sessionOf(player.getUUID()).filter(s -> s.plot() != null).map(TutorialSession::sandboxId);
    }

    /** A tour that ends on a wait plays its ending in the world, which a screen would hide. */
    public static boolean isEnding(long sandboxId) {
        return sessionOf(sandboxId).filter(session -> session.stepIndex() == session.def().steps().size() - 1
                && session.def().steps().getLast().completeWhen().isWait()).isPresent();
    }

    public static Optional<TutorialSession> sessionOf(long sandboxId) {
        return Tutorials.sessions().stream().filter(s -> s.sandboxId() == sandboxId && !s.ended()).findFirst();
    }

    /** What the sandbox has delivered, as a progression snapshot; empty once its session ended. */
    public static Optional<ProgressionSnapshot> snapshot(long sandboxId) {
        return sessionOf(sandboxId).map(TutorialSandbox::snapshot);
    }

    static ProgressionSnapshot snapshot(TutorialSession session) {
        return new ProgressionSnapshot(session.sandboxId(), java.util.Set.of(), null, false, session.sandboxDelivered(), 1);
    }

    /**
     * Targets a milestone in the player's session; false when they have none. A tutorial that teaches goals keeps to
     * them: clearing the target or taking another one would leave its next step with nothing to deliver.
     */
    public static boolean target(ServerPlayer player, @Nullable String milestoneKey) {
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID()).filter(playing -> playing.plot() != null);
        if (session.isEmpty()) {
            return false;
        }
        List<SandboxMilestones.Milestone> goals = goals(session.get());
        if (!goals.isEmpty() && goals.stream().noneMatch(goal -> goal.key().equals(milestoneKey))) {
            return false;
        }
        session.get().sandboxTarget(milestoneKey);
        sync(session.get(), player.server);
        if (milestoneKey != null) {
            TriggerBus.fire(player, TriggerEvent.of("milestone_targeted", Map.of("milestone", milestoneKey)));
        }
        return true;
    }

    public static MilestoneResult deliver(ServerPlayer player, String milestoneKey) {
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID()).filter(playing -> playing.plot() != null);
        if (session.isEmpty()) {
            return MilestoneResult.NO_PROGRESSION;
        }
        if (!session.get().sandboxDeliver(milestoneKey)) {
            return MilestoneResult.ALREADY_DONE;
        }
        sync(session.get(), player.server);
        TriggerBus.fire(player, TriggerEvent.of("milestone_delivered", Map.of("milestone", milestoneKey, "all", false)));
        return MilestoneResult.COMPLETED;
    }

    /** The HUD target line and the stage band of every member show the sandbox, not their real progression. */
    static void sync(TutorialSession session, MinecraftServer server) {
        ProgressionSnapshot snapshot = snapshot(session);
        for (ServerPlayer member : session.online(server)) {
            PacketDistributor.sendToPlayer(member, new ClientboundProgressionStatePacket(snapshot));
            CraftingGrids.rematch(member);
            PacketDistributor.sendToPlayer(member, goal(session, member.clientInformation().language()));
            PacketDistributor.sendToPlayer(member, goalsOf(member));
        }
        ElevatorGoals.refreshOpen(server, session.sandboxId());
    }

    /** The HUD's goal line inside a tutorial plot; empty for a player who is not in one. */
    public static Optional<ClientboundUpdateTargetNamePacket> goalOf(ServerPlayer player, String language) {
        return idOf(player).flatMap(TutorialSandbox::sessionOf).map(session -> goal(session, language));
    }

    /** The milestones the tutorial's steps ask the player to target or deliver. */
    private static List<SandboxMilestones.Milestone> goals(TutorialSession session) {
        return session.def().steps().stream().map(step -> step.completeWhen().args()).filter(args -> args.has("milestone"))
                .map(args -> args.get("milestone").getAsString()).distinct().flatMap(key -> SandboxMilestones.get(key).stream()).toList();
    }

    /** What the progression page shows inside a tutorial plot; empty for a player who is not in one. */
    public static ClientboundTourGoalsPacket goalsOf(ServerPlayer player) {
        return new ClientboundTourGoalsPacket(idOf(player).flatMap(TutorialSandbox::sessionOf).map(session -> new ClientboundTourGoalsPacket.Tour(
                Optional.ofNullable(session.sandboxTarget()), List.copyOf(session.sandboxDelivered()),
                goals(session).stream().map(goal -> new ClientboundTourGoalsPacket.Goal(goal.key(),
                        goal.deliver().stream().map(stack -> new ClientboundTourGoalsPacket.Cost(idOf(stack), stack.getCount())).toList(),
                        goal.unlocks().stream().map(TutorialSandbox::idOf).toList())).toList())));
    }

    private static String idOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static ClientboundUpdateTargetNamePacket goal(TutorialSession session, String language) {
        return openTarget(session)
                .map(milestone -> ClientboundUpdateTargetNamePacket.milestone(WebsiteText.of(milestone.title(language))))
                .orElseGet(() -> session.def().id().equals(TutorialUi.NEW_PLAYER) ? ClientboundUpdateTargetNamePacket.tour()
                        : ClientboundUpdateTargetNamePacket.plot(session.def().title().render(language)));
    }

    /** The session's target while it is not delivered. */
    public static Optional<SandboxMilestones.Milestone> openTarget(TutorialSession session) {
        return SandboxMilestones.get(session.sandboxTarget()).filter(milestone -> !session.sandboxDelivered().contains(milestone.key()));
    }
}
