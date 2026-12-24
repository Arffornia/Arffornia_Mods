package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.client.rocket.LaunchStrip;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket.Kind;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the goal line says next to the team's own launch site: the build step, or what the goal still waits for. The
 * client only knows a site it has received, so further away the line is the goal alone.
 *
 * @param lead a word in the accent before the title, dropped when both do not fit
 * @param next the item to bring, or null
 */
record GoalReminder(@Nullable Component lead, Component title, boolean opensGraph, @Nullable Share next, List<Component> notes) {
    @Nullable
    private static GoalReminder pinned;

    /** How much of an item the goal asks for is delivered. */
    record Share(@Nullable Item item, int given, int asked) {
    }

    /**
     * @param buildStep the step the site waits for, null once it stands
     * @param backIn    how long until the rocket in flight is on its pad again, or null
     */
    record Site(@Nullable Component buildStep, List<Share> goal, @Nullable String backIn) {
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("hud.arffornia.target." + key, args);
    }

    static GoalReminder of(ClientboundUpdateTargetNamePacket goal, boolean isStepShown, boolean holdsKit, boolean hasGraph, @Nullable Site site, Component whereToDeliver) {
        boolean isChoosing = goal.kind() == Kind.CHOOSE;
        GoalReminder plain = new GoalReminder(goal.kind() == Kind.MILESTONE ? text("label") : null, goal.targetName(), isChoosing, null, List.of());
        // A tutorial step on screen says itself what to do.
        if (isStepShown || goal.kind() == Kind.TOUR) {
            return plain;
        }
        if (site == null) {
            return isChoosing && holdsKit ? new GoalReminder(null, Component.translatable("gui.arffornia.next.place_elevator"), false, null, List.of()) : plain;
        }
        if (isChoosing) {
            // The key would open an error page; the launch post lists the goals too.
            GoalReminder choose = new GoalReminder(null, goal.targetName(), hasGraph, null, List.of());
            return site.buildStep() != null ? new GoalReminder(text("build"), site.buildStep(), false, null, List.of(text("at_post")))
                    : site.backIn() == null ? hasGraph ? choose : choose.with(null, text("at_post"))
                    : choose.with(null, text("in_flight"), Component.translatable("gui.arffornia.rocket.back_in", site.backIn()));
        }
        if (site.goal().isEmpty()) {
            return plain;
        }
        return site.goal().stream().filter(share -> share.given() < share.asked()).findFirst().map(share -> plain.with(share, whereToDeliver))
                .orElseGet(() -> plain.with(null, text("launch")));
    }

    private GoalReminder with(@Nullable Share wanted, Component... said) {
        return new GoalReminder(lead, title, opensGraph, wanted, List.of(said));
    }

    static GoalReminder now(ClientboundUpdateTargetNamePacket goal, boolean isStepShown) {
        if (pinned != null) {
            return pinned;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean holdsKit = mc.player != null && mc.player.getInventory().contains(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
        return of(goal, isStepShown, holdsKit, WebProgression.isAvailable(), site(mc), SyncedProgressionState.whereToDeliver());
    }

    @Nullable
    private static Site site(Minecraft mc) {
        long team = SyncedProgressionState.get().id();
        if (team == ModAttachments.NO_PROGRESSION || mc.level == null) {
            return null;
        }
        return SpaceElevatorBlockEntity.clientElevators().stream().filter(elevator -> elevator.getLevel() == mc.level && elevator.getLinkedProgressionId() == team).findFirst()
                .map(elevator -> {
                    int next = elevator.phase() + 1;
                    boolean stands = next > ElevatorPhases.LAST;
                    RocketPad.Moment now = elevator.pad().moment(mc.level.getGameTime());
                    boolean isAway = stands && now.flying() && now.seconds() >= now.timing().liftoff && now.seconds() < now.timing().seated();
                    return new Site(stands ? null : Component.translatable("gui.arffornia.space_elevator.phase_title", ElevatorPhases.name(next), next, ElevatorPhases.LAST),
                            elevator.wants().stream().filter(Want::isGoal).map(want -> new Share(want.item(), want.given(), want.asked())).toList(), isAway ? LaunchStrip.clock(now.timing().seated() - now.seconds()) : null);
                }).orElse(null);
    }

    /** Pins a delivery for screenshots, or nothing. */
    static void pin(@Nullable ClientboundUpdateTargetNamePacket goal, Share share) {
        pinned = goal == null ? null : of(goal, false, false, true, new Site(null, List.of(share), null), SyncedProgressionState.whereToDeliver());
    }
}
