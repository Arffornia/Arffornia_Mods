package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundProgressionStatePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.recipe.staged.CraftingGrids;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The sandbox progression of a plot (spec 023 D2): targeting and delivering inside the tutorial dimension go to the
 * session, never to the real progression or the website, and still fire the triggers the tutorial waits for. Each
 * session has a negative progression id that machines in its plot are linked to, so the Crafter, the Space Elevator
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

    /** Targets a milestone in the player's session; false when they have none. */
    public static boolean target(ServerPlayer player, @Nullable String milestoneKey) {
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
        if (session.isEmpty()) {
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
        Optional<TutorialSession> session = Tutorials.sessionOf(player.getUUID());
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
            String language = member.clientInformation().language();
            Component target = SandboxMilestones.get(session.sandboxTarget())
                    .map(m -> fr.thegostsniperfr.arffornia.api.WebsiteText.of(m.title(language)))
                    .orElseGet(() -> Component.translatable("hud.arffornia.target.none"));
            PacketDistributor.sendToPlayer(member, new ClientboundUpdateTargetNamePacket(target));
        }
    }
}
