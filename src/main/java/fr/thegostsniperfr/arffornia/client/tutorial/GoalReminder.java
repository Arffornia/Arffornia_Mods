package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockHologram;
import fr.thegostsniperfr.arffornia.client.rocket.LaunchStrip;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket.Kind;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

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
    /** The HUD asks several times a frame, for heights and for the line itself. */
    @Nullable
    private static Seen seen;

    private record Seen(int tick, ClientboundUpdateTargetNamePacket goal, boolean isStepShown, GoalReminder shown) {
    }

    /** How much of an item the goal asks for is delivered, and how much of it the player has in their bag. */
    record Share(@Nullable Item item, int given, int asked, int carried) {
        private int missing() {
            return Math.max(0, asked - given);
        }

        private boolean isToBeMade() {
            return carried < missing();
        }
    }

    /**
     * @param buildStep the step the site waits for, null once it stands or while the first goal comes before it
     * @param backIn    how long until the rocket in flight is on its pad again, or null
     * @param readyIn   how long until the rocket can take the next goal, or null when it can
     */
    record Site(@Nullable Component buildStep, List<Share> goal, @Nullable String backIn, @Nullable String readyIn) {
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("hud.arffornia.target." + key, args);
    }

    /** The Noyau module is what the player does next: nothing has to be placed or built before the site can take it. */
    static boolean asksForModule(ClientboundUpdateTargetNamePacket goal, boolean isStepShown, boolean holdsKit, @Nullable Site site) {
        return goal.kind() == Kind.MODULE && !isStepShown && (site == null ? !holdsKit || goal.hasSite() : site.buildStep() == null);
    }

    /** What the player picked in the help takes the line: its page is closed, and nothing else on screen says it. */
    static GoalReminder following(Followed picked, Component goal) {
        Component again = text("read_again", Component.keybind(TutorialKeys.HELP.getName()));
        return new GoalReminder(text("followed"), picked.title(), false, null, picked.how() == null ? List.of(again, text("then", goal)) : List.of(picked.how(), again, text("then", goal)));
    }

    /** A line that names a goal without saying what to do about it gives the key that does. */
    GoalReminder orHelp(Kind goal, boolean isStepShown) {
        return isStepShown || goal == Kind.TOUR || next != null || !notes.isEmpty() ? this
                : new GoalReminder(lead, title, opensGraph, null, List.of(text("what_now", Component.keybind(TutorialKeys.HELP.getName()))));
    }

    static GoalReminder of(ClientboundUpdateTargetNamePacket goal, boolean isStepShown, boolean holdsKit, boolean hasGraph, @Nullable Site site, Component whereToDeliver) {
        if (goal.kind() == Kind.LESSON) {
            return new GoalReminder(text("lesson"), goal.targetName(), false, null, List.of(text("lesson.why"),
                    text("lesson.open", Component.keybind(TutorialKeys.MENU.getName())), text("lesson.later", Component.keybind(TutorialKeys.HINT.getName()))));
        }
        boolean isChoosing = goal.kind() == Kind.CHOOSE;
        GoalReminder plain = new GoalReminder(goal.kind() == Kind.MILESTONE ? text("label") : null, goal.targetName(), isChoosing && hasGraph, null, List.of());
        // A tutorial step on screen says itself what to do.
        if (isStepShown || goal.kind() == Kind.TOUR) {
            return plain;
        }
        boolean isToBePlaced = site == null && holdsKit && !goal.hasSite();
        if (asksForModule(goal, false, holdsKit, site)) {
            return new GoalReminder(text("lesson"), goal.targetName(), false, null, List.of(text("module.where")));
        }
        if (site == null) {
            return isToBePlaced && (isChoosing || goal.kind() == Kind.MODULE) ? new GoalReminder(null, Component.translatable("gui.arffornia.next.place_elevator"), false, null, List.of()) : plain;
        }
        if (site.buildStep() != null && (isChoosing || site.goal().isEmpty())) {
            return new GoalReminder(text("build"), site.buildStep(), false, null, List.of(text("at_post")));
        }
        if (isChoosing) {
            return site.backIn() == null ? hasGraph ? plain : plain.with(null, text("at_post"))
                    : plain.with(null, text("in_flight"), Component.translatable("gui.arffornia.rocket.back_in", site.backIn()));
        }
        if (site.goal().isEmpty()) {
            return plain;
        }
        return site.goal().stream().filter(share -> share.given() < share.asked()).findFirst()
                .map(share -> plain.with(share, Stream.of(
                        share.carried() > 0 ? text("carried", Math.min(share.carried(), share.missing())) : null,
                        share.isToBeMade() ? text("how", Component.keybind(TutorialKeys.HELP.getName())) : null,
                        whereToDeliver).filter(Objects::nonNull).toArray(Component[]::new)))
                .orElseGet(() -> plain.with(null, site.readyIn() == null ? text("launch") : text("ready_in", site.readyIn())));
    }

    private GoalReminder with(@Nullable Share wanted, Component... said) {
        return new GoalReminder(lead, title, opensGraph, wanted, List.of(said));
    }

    static GoalReminder now(ClientboundUpdateTargetNamePacket goal, boolean isStepShown) {
        if (pinned != null) {
            return pinned;
        }
        Minecraft mc = Minecraft.getInstance();
        if (seen == null || seen.tick != mc.gui.getGuiTicks() || seen.goal != goal || seen.isStepShown != isStepShown) {
            GoalReminder line = of(goal, isStepShown, holdsKit(mc), WebProgression.isAvailable(), site(mc), SyncedProgressionState.whereToDeliver());
            // The key hint of a building plan would climb to the crosshair over a taller goal line in a small window.
            seen = new Seen(mc.gui.getGuiTicks(), goal, isStepShown, MultiblockHologram.isGuiding() ? line : line.orHelp(goal.kind(), isStepShown));
        }
        return seen.shown;
    }

    static boolean isWaitingFor(String item) {
        return seen != null && seen.shown.next != null && BuiltInRegistries.ITEM.getKey(seen.shown.next.item()).toString().equals(item);
    }

    static boolean asksForModuleNow(ClientboundUpdateTargetNamePacket goal, boolean isStepShown) {
        Minecraft mc = Minecraft.getInstance();
        return goal.kind() == Kind.MODULE && asksForModule(goal, isStepShown, holdsKit(mc), site(mc));
    }

    private static boolean holdsKit(Minecraft mc) {
        return mc.player != null && mc.player.getInventory().contains(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()));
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
                    long tick = mc.level.getGameTime();
                    RocketPad.Moment now = elevator.pad().moment(tick);
                    boolean isAway = stands && now.flying() && now.seconds() >= now.timing().liftoff && now.seconds() < now.timing().seated();
                    return new Site(stands || SyncedProgressionState.isFirstGoalDue(team, elevator.phase()) ? null : ElevatorPhases.name(next),
                            elevator.wants().stream().filter(Want::isGoal).map(want -> new Share(want.item(), want.given(), want.asked(), mc.player == null ? 0 : mc.player.getInventory().countItem(want.item()))).toList(), isAway ? LaunchStrip.clock(now.timing().seated() - now.seconds()) : null,
                            stands && elevator.pad().isBusy(tick) ? LaunchStrip.clock(elevator.pad().awayFor(tick) / 20.0) : null);
                }).orElse(null);
    }

    /** Pins a delivery for screenshots, or nothing. */
    static void pin(@Nullable ClientboundUpdateTargetNamePacket goal, Share share) {
        pinned = goal == null ? null : of(goal, false, false, true, new Site(null, List.of(share), null, null), SyncedProgressionState.whereToDeliver());
    }
}
