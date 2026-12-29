package fr.thegostsniperfr.arffornia.tutorial;

import com.google.gson.JsonElement;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.web.TargetMilestones;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The solution bot (spec 023 Authoring and testing): plays a tutorial by running each step's {@code solution} through
 * the real game paths (placing, breaking, targeting, delivering) and reports the first step that does not complete.
 */
public final class TutorialBot {
    /** Ticks a step may take after its solution ran before the bot gives up on it. */
    static final int STEP_TIMEOUT_TICKS = 100;
    /** Ticks the bot waits for a plot to be pasted when its tutorial starts queued. */
    static final int PLOT_WAIT_TICKS = 30 * 20;

    public record Result(boolean passed, String step, String reason) {
    }

    private static final List<Run> RUNS = new ArrayList<>();

    private static final class Run {
        final ServerPlayer player;
        final ResourceLocation id;
        final Consumer<Result> done;
        int stepIndex = -1;
        int actionIndex;
        long resumeAt;
        long deadline;
        long now;

        Run(ServerPlayer player, ResourceLocation id, Consumer<Result> done) {
            this.player = player;
            this.id = id;
            this.done = done;
        }
    }

    private TutorialBot() {
    }

    public static void start(ServerPlayer player, ResourceLocation id, Consumer<Result> done) {
        Tutorials.Begin begin = Tutorials.begin(player, id, "bot");
        if (begin.outcome() != Tutorials.Outcome.STARTED && begin.outcome() != Tutorials.Outcome.RESUMED && begin.outcome() != Tutorials.Outcome.QUEUED) {
            done.accept(new Result(false, "", "could not start: " + begin.outcome() + " " + begin.detail()));
            return;
        }
        RUNS.add(new Run(player, id, done));
    }

    static void tick(MinecraftServer server) {
        if (RUNS.isEmpty()) {
            return;
        }
        for (Run run : List.copyOf(RUNS)) {
            Optional<Result> result = step(run);
            if (result.isPresent()) {
                RUNS.remove(run);
                run.done.accept(result.get());
            }
        }
    }

    private static Optional<Result> step(Run run) {
        run.now++;
        Optional<TutorialSession> found = Tutorials.sessionOf(run.player.getUUID());
        boolean started = found.map(s -> s.def().id().equals(run.id)).orElse(false);
        if (!started && run.stepIndex < 0 && run.now < PLOT_WAIT_TICKS) {
            // Queued: first_steps may run meanwhile (spec 023 Concurrency); the bot answers Go now like a player.
            Tutorials.spaces().accept(run.player);
            return Optional.empty();
        }
        if (found.isEmpty() || !found.get().def().id().equals(run.id)) {
            TutorialStatus status = Tutorials.progress(run.player, run.id).status();
            return Optional.of(status == TutorialStatus.COMPLETED
                    ? new Result(true, "", "")
                    : new Result(false, "", "the session ended as " + status.getSerializedName()));
        }
        TutorialSession session = found.get();
        if (session.stepIndex() != run.stepIndex) {
            run.stepIndex = session.stepIndex();
            run.actionIndex = 0;
            run.resumeAt = run.now;
            run.deadline = Long.MAX_VALUE;
        }
        List<TutorialAction> solution = session.step().solution();
        while (run.actionIndex < solution.size() && run.now >= run.resumeAt) {
            TutorialAction action = solution.get(run.actionIndex++);
            if ("wait".equals(action.type())) {
                run.resumeAt = run.now + Math.round(action.args().get("seconds").getAsDouble() * 20);
            } else {
                try {
                    perform(run.player, session, action);
                } catch (RuntimeException e) {
                    return Optional.of(new Result(false, session.step().id(), action.type() + " failed: " + e));
                }
                if (Tutorials.sessionOf(run.player.getUUID()).map(s -> s != session || s.stepIndex() != run.stepIndex).orElse(true)) {
                    return Optional.empty();
                }
            }
        }
        if (run.actionIndex >= solution.size() && run.deadline == Long.MAX_VALUE) {
            run.deadline = Math.max(run.now, run.resumeAt) + STEP_TIMEOUT_TICKS;
        }
        if (run.now > run.deadline) {
            String step = session.step().id();
            Tutorials.leave(run.player, TutorialHooks.LeaveReason.LEAVE);
            return Optional.of(new Result(false, step, "the step did not complete after its solution"));
        }
        return Optional.empty();
    }

    /**
     * A skipped step gets its effect (spec 023 never blocking): the bot plays its solution for the player before the
     * engine moves on, so a skipped "pick a goal" still leaves a target. In a plot everything is the sandbox's and the
     * inventory goes back on the way out, so every action runs. In the real world only a target is set: a skip never
     * gives items, places blocks or completes a milestone there (milestones complete only by a delivery, ADR 0017).
     * Waits and client reports only pace, and the skip itself ends the step.
     */
    static void playForSkip(ServerPlayer player, TutorialSession session) {
        boolean inPlot = session.plot() != null && TutorialDimension.isIn(player);
        int index = session.stepIndex();
        for (TutorialAction action : session.step().solution()) {
            String type = action.type();
            if ("wait".equals(type) || "client_report".equals(type) || !inPlot && !"target_milestone".equals(type)) {
                continue;
            }
            try {
                perform(player, session, action);
            } catch (RuntimeException e) {
                fr.thegostsniperfr.arffornia.Arffornia.LOGGER.warn("Tutorial {}: skipping step {}, {} failed: {}", session.def().id(), session.step().id(), type, e.toString());
            }
            if (session.ended() || session.stepIndex() != index) {
                return;
            }
        }
    }

    /**
     * Plays a step's solution in a rebuilt plot to bring the factory to where that step left it (a step back): every
     * action but the waits and client reports, which only pace. Only called while the engine ignores triggers.
     */
    static void replay(ServerPlayer player, TutorialSession session, TutorialStep step) {
        for (TutorialAction action : step.solution()) {
            if ("wait".equals(action.type()) || "client_report".equals(action.type())) {
                continue;
            }
            try {
                perform(player, session, action);
                if ("place_block".equals(action.type())) {
                    Item placed = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(action.string("block"))).asItem();
                    player.getInventory().clearOrCountMatchingItems(stack -> stack.is(placed), 1, player.inventoryMenu.getCraftSlots());
                }
            } catch (RuntimeException e) {
                fr.thegostsniperfr.arffornia.Arffornia.LOGGER.warn("Tutorial {}: replaying step {}, {} failed: {}", session.def().id(), step.id(), action.type(), e.toString());
            }
        }
    }

    private static void perform(ServerPlayer player, TutorialSession session, TutorialAction action) {
        ServerLevel level = session.plot() != null ? session.plot().level() : player.serverLevel();
        switch (action.type()) {
            case "target_milestone" -> TargetMilestones.request(player, action.string("milestone"));
            case "deliver_milestone" -> ProgressionEventSender.milestoneCompleted(player, action.string("milestone"));
            case "place_block" -> {
                BlockPos pos = pos(session, action);
                Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(action.string("block")));
                level.setBlockAndUpdate(pos, placedState(block, action));
                if (EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP)) {
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                } else {
                    // A block that builds itself when placed (the Space Elevator's upper part and its progression link) needs the item's own hook.
                    block.setPlacedBy(level, pos, level.getBlockState(pos), player, new ItemStack(block));
                }
            }
            case "break_block" -> player.gameMode.destroyBlock(pos(session, action));
            case "build_elevator" -> buildElevator(player, action.integer("phase", ElevatorPhases.FOUNDATION));
            case "interact_block" -> {
                BlockPos pos = pos(session, action);
                if (action.args().has("item")) {
                    int slot = player.getInventory().findSlotMatchingItem(stack(action));
                    if (slot < 0 && session.stock.take(level, player, held -> held.is(stack(action).getItem()))) {
                        slot = player.getInventory().findSlotMatchingItem(stack(action));
                    }
                    if (slot < 0) {
                        throw new IllegalStateException("the player has no " + action.string("item"));
                    }
                    player.getInventory().pickSlot(slot);
                }
                player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            }
            case "craft_item" -> {
                ItemStack crafted = stack(action);
                EventHooks.firePlayerCraftingEvent(player, crafted.copy(), new SimpleContainer(9));
                player.getInventory().placeItemBackInInventory(crafted);
            }
            case "insert_item" -> {
                BlockPos pos = pos(session, action);
                if (!(level.getBlockEntity(pos) instanceof MachineBlockEntity machine)) {
                    throw new IllegalStateException("no machine at " + pos.toShortString());
                }
                ItemStack rest = ItemHandlerHelper.insertItem(action.args().has("slot") ? machine.fuelSlot() : machine.items(), stack(action), false);
                if (!rest.isEmpty()) {
                    throw new IllegalStateException("the machine at " + pos.toShortString() + " has no room for " + rest);
                }
            }
            case "obtain_item" -> {
                ItemEntity item = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack(action));
                item.setNoPickUpDelay();
                level.addFreshEntity(item);
                item.playerTouch(player);
            }
            case "move_to" -> {
                BlockPos pos = pos(session, action);
                player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), player.getXRot());
                if (player.level() == level) {
                    // A fake player's connection ignores teleports.
                    player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                }
            }
            case "client_report" -> {
                Map<String, Object> args = new HashMap<>();
                for (Map.Entry<String, JsonElement> entry : action.args().entrySet()) {
                    if (!entry.getKey().equals("trigger")) {
                        args.put(entry.getKey(), entry.getValue().getAsString());
                    }
                }
                Tutorials.clientReport(player, TriggerEvent.of(action.string("trigger"), args));
            }
            default -> throw new IllegalStateException("no bot for " + action.type());
        }
    }

    /** A block that must point somewhere (a hopper into a port) is placed as its step asks. */
    private static BlockState placedState(Block block, TutorialAction action) {
        BlockState state = block.defaultBlockState();
        return action.args().has("facing") ? state.setValue(BlockStateProperties.FACING_HOPPER, Direction.byName(action.string("facing"))) : state;
    }

    /**
     * Fills the team's Space Elevator with each phase's materials and builds it up to {@code phase}, as its screen does.
     * The player paid nothing, so dismantling refunds none of these phases.
     */
    public static void buildElevator(ServerPlayer player, int phase) {
        GlobalPos at = PlacedElevators.get(player.server).first(Progressions.activeProgressionOf(player))
                .orElseThrow(() -> new IllegalStateException("the team has no Space Elevator"));
        ServerLevel level = player.server.getLevel(at.dimension());
        if (level == null || !(level.getBlockEntity(at.pos()) instanceof SpaceElevatorBlockEntity elevator)) {
            throw new IllegalStateException("no Space Elevator at " + at);
        }
        while (elevator.phase() < phase) {
            for (ElevatorPhases.Cost cost : ElevatorPhases.cost(elevator.phase() + 1)) {
                ItemHandlerHelper.insertItemStacked(elevator.itemHandler, new ItemStack(cost.item(), cost.count()), false);
            }
            SpaceElevatorBlockEntity.BuildStatus status = elevator.buildNextPhaseUnpaid(player);
            if (status != SpaceElevatorBlockEntity.BuildStatus.BUILT) {
                throw new IllegalStateException("the Space Elevator did not build: " + status);
            }
        }
    }

    private static BlockPos pos(TutorialSession session, TutorialAction action) {
        BlockPos origin = session.origin() == null ? BlockPos.ZERO : session.origin();
        return TutorialActions.at(origin, action.args().getAsJsonArray("pos"));
    }

    private static ItemStack stack(TutorialAction action) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(action.string("item"))), action.integer("count", 1));
    }

    /** For GameTests: drops runs left by a failed test. */
    public static void resetForTests() {
        RUNS.clear();
    }
}
