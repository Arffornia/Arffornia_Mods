package fr.thegostsniperfr.arffornia.machine.accelerator;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Issue;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Problem;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Pylon;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.RingState;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.Segment;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator.SegmentCheck;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * The Particle Accelerator's Injector (spec 022), a formed 3x3x3 structure. It holds the only copy of its ring: the
 * pylons in beam order, which segments are linked and each segment's last check, a ring id and a generation that grows
 * with every link change. Segments are checked when linked, when a block on their line changes and on a ring check,
 * never per tick; the {@link RingState} is then judged from those checks without reading the world.
 */
public class InjectorBlockEntity extends MultiblockMachineBlockEntity {
    /** How long a refused link stays drawn in red, in ticks. */
    public static final int REFUSED_GUIDE_TICKS = 60;
    private static final int DIRTY_RETRY_TICKS = 20;

    public enum LinkResult { LINKED, REROUTED, CLOSED, UNLINKED, REFUSED }

    public record LinkOutcome(LinkResult result, @Nullable Issue issue) {
        static LinkOutcome refused(Issue issue) {
            return new LinkOutcome(LinkResult.REFUSED, issue);
        }
    }

    private static final class SegmentState {
        private boolean linked;
        @Nullable
        private SegmentCheck check;
        private boolean dirty;

        private SegmentState(boolean linked, @Nullable SegmentCheck check) {
            this.linked = linked;
            this.check = check;
        }
    }

    /** A segment as the client draws it: its two ends and whether the beam may pass. */
    public record GuideView(BlockPos from, BlockPos to, boolean valid) {
    }

    /**
     * What the client animates the beam from (spec 022 FX), sent with the state change only: the recipe's detector
     * type (its beam colour), the beam energy as a fraction of the recipe's at the state start and the tick it
     * reaches it, the ring's detectors, and where a lost beam left the ring and ended.
     */
    public record BeamView(RunState run, long since, @Nullable ResourceLocation detector, float spinFrom, long spinEnd,
                           List<BlockPos> detectors, @Nullable BlockPos lossFrom, @Nullable BlockPos lossEnd, boolean lossHit) {
        public static final BeamView NONE = new BeamView(RunState.OPEN, 0, null, 0, 0, List.of(), null, null, false);
    }

    /** The run (spec 022): open ring, ready, spinning up, colliding, dumping cleanly, or cooling down after a lost beam. */
    public enum RunState { OPEN, READY, SPIN_UP, COLLIDING, DUMP, BEAM_LOSS }

    /** One collision per detector per cycle, at least one second apart. */
    public static final int COLLISION_TICKS = 20;
    public static final int COOLDOWN_TICKS = 600;
    public static final int DUMP_SHOW_TICKS = 20;
    public static final int TANK_CAPACITY = 8_000;
    /** A run starts only with this many ticks of booster power in the buffer. */
    private static final int START_BUFFER_TICKS = 20;
    private static final int START_RETRY_TICKS = 20;

    private final FluidTank medium = new FluidTank(TANK_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private RunState run = RunState.OPEN;
    private RingState runRing = RingState.EMPTY;
    private double beamEnergy;
    private double keptEnergy;
    @Nullable
    private ResourceLocation recipeId;
    private long stateSince;
    private long nextCollision;
    private long nextStartTry;
    private long collisions;
    private boolean stopSignal;
    @Nullable
    private UUID owner;
    @Nullable
    private BlockPos[] lossHint;
    @Nullable
    private BlockPos lossFrom;
    @Nullable
    private BlockPos lossTo;
    @Nullable
    private BeamLoss.Outcome lastLoss;
    private BiPredicate<ServerLevel, BlockPos> detectorLoaded = ServerLevel::isLoaded;
    private final List<Pylon> pylons = new ArrayList<>();
    private final List<SegmentState> segments = new ArrayList<>();
    private long ringId;
    private int generation;
    private RingState state = RingState.EMPTY;
    private boolean noticesRead;
    private boolean anyDirty;
    private long nextDirtyCheck;
    private List<GuideView> clientGuides = List.of();
    private BeamView clientBeam = BeamView.NONE;
    @Nullable
    private GuideView refused;
    private long refusedUntil;

    public InjectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ACCELERATOR_INJECTOR_BE.get(), MachineTypes.INJECTOR, pos, state);
    }

    /** Where the beam starts and ends: the Injector's controller block. */
    public BlockPos beamPos() {
        return worldPosition;
    }

    @Override
    public void serverTick(ServerLevel level) {
        if (!noticesRead) {
            readNotices(level);
            stopSignal = level.hasNeighborSignal(worldPosition);
        }
        if (anyDirty && level.getGameTime() >= nextDirtyCheck) {
            recheckDirty(level);
        }
        tickRun(level);
    }

    private void readNotices(ServerLevel level) {
        noticesRead = true;
        AcceleratorRings rings = AcceleratorRings.get(level);
        AcceleratorRings.Notices notices = rings.take(worldPosition);
        notices.removedPylons().forEach(this::pylonRemoved);
        notices.dirtySegments().forEach(this::segmentChanged);
        if (!rings.has(worldPosition) && !pylons.isEmpty()) {
            publish(level);
        }
    }

    private void recheckDirty(ServerLevel level) {
        boolean stillDirty = false;
        for (int i = 0; i < segments.size(); i++) {
            SegmentState segment = segments.get(i);
            if (!segment.dirty) {
                continue;
            }
            SegmentCheck check = check(level, i);
            if (check.issue() != null && check.issue().problem() == Problem.UNLOADED) {
                stillDirty = true;
                continue;
            }
            segment.check = check;
            segment.dirty = false;
        }
        anyDirty = stillDirty;
        nextDirtyCheck = level.getGameTime() + DIRTY_RETRY_TICKS;
        reevaluate();
    }

    /** A block on segment {@code index}'s line changed: the segment is unknown until checked on the next tick. */
    void segmentChanged(int index) {
        if (index >= 0 && index < segments.size() && segments.get(index).linked) {
            segments.get(index).dirty = true;
            anyDirty = true;
            nextDirtyCheck = 0;
            reevaluate();
        }
    }

    /** A pylon of this ring loaded: when it saw an older ring generation, its two segments are checked again. */
    void pylonLoaded(PylonBlockEntity pylon) {
        int node = nodeIndex(pylon.getBlockPos());
        if (node <= 0 || !pylon.servesRing(worldPosition, ringId())) {
            pylon.leaveRing();
            return;
        }
        if (pylon.generation() != generation) {
            segmentChanged(node - 1);
            segmentChanged(node);
            pylon.seeGeneration(generation);
        }
    }

    // ---- links -----------------------------------------------------------------------------------------------------

    /**
     * Links the segment from node {@code from} (the Injector or a pylon of this ring) to {@code to}. A free pylon is
     * inserted after {@code from}; when {@code from} was already linked onward, the ring is re-routed through the new
     * pylon in one step, or not at all. The next node of the ring (or the previous one) links or unlinks the segment
     * between them. Every new segment is checked before anything changes.
     */
    public LinkOutcome link(ServerLevel level, BlockPos from, BlockPos to) {
        int fromNode = nodeIndex(from);
        if (fromNode < 0) {
            return LinkOutcome.refused(Issue.at(Problem.NOT_CLOSED, from));
        }
        int toNode = nodeIndex(to);
        if (toNode >= 0) {
            return linkWithinRing(level, fromNode, toNode, to);
        }
        return insert(level, fromNode, to);
    }

    private LinkOutcome linkWithinRing(ServerLevel level, int fromNode, int toNode, BlockPos to) {
        int nodes = nodeCount();
        int segment;
        if (toNode == (fromNode + 1) % nodes) {
            segment = fromNode;
        } else if (fromNode == (toNode + 1) % nodes) {
            segment = toNode;
        } else {
            return LinkOutcome.refused(Issue.at(Problem.ALREADY_IN_RING, to));
        }
        SegmentState state = segments.get(segment);
        if (state.linked) {
            lossHint = new BlockPos[]{node(segment), node(segment + 1)};
            state.linked = false;
            state.check = null;
            state.dirty = false;
            commit(level);
            return new LinkOutcome(LinkResult.UNLINKED, null);
        }
        SegmentCheck check = check(level, segment);
        if (check.issue() != null) {
            showRefused(level, node(segment), node(segment + 1));
            return LinkOutcome.refused(check.issue());
        }
        Issue bend = firstBendIssue(segment, segment + 1, segment, true);
        if (bend != null) {
            showRefused(level, node(segment), node(segment + 1));
            return LinkOutcome.refused(bend);
        }
        state.linked = true;
        state.check = check;
        commit(level);
        return new LinkOutcome(allLinked() ? LinkResult.CLOSED : LinkResult.LINKED, null);
    }

    private LinkOutcome insert(ServerLevel level, int fromNode, BlockPos to) {
        if (!(level.getBlockEntity(to) instanceof PylonBlockEntity pylon)) {
            return LinkOutcome.refused(Issue.at(Problem.NOT_CLOSED, to));
        }
        AcceleratorRings rings = AcceleratorRings.get(level);
        if (rings.ownerOf(to).filter(owner -> !owner.equals(worldPosition)).isPresent()) {
            return LinkOutcome.refused(Issue.at(Problem.IN_ANOTHER_RING, to));
        }
        if (pylon.progressionId() != linkedProgressionId()) {
            return LinkOutcome.refused(Issue.at(Problem.NOT_YOURS, to));
        }
        if (pylons.size() >= RingValidator.MAX_PYLONS) {
            return LinkOutcome.refused(new Issue(Problem.TOO_MANY_PYLONS, to, pylons.size() + 1, RingValidator.MAX_PYLONS));
        }
        List<BlockPos> positions = new ArrayList<>(pylons.stream().map(Pylon::pos).toList());
        positions.add(to);
        int span = RingValidator.span(worldPosition, positions);
        if (span > RingValidator.MAX_SPAN) {
            return LinkOutcome.refused(new Issue(Problem.TOO_WIDE, to, span, RingValidator.MAX_SPAN));
        }
        Issue notLevel = RingValidator.levelIssue(worldPosition, to);
        if (notLevel != null) {
            showRefused(level, node(fromNode), to);
            return LinkOutcome.refused(notLevel);
        }
        boolean reroute = !pylons.isEmpty() && segments.get(fromNode).linked;
        List<Pylon> beforePylons = List.copyOf(pylons);
        List<SegmentState> beforeSegments = List.copyOf(segments);
        pylons.add(fromNode, new Pylon(to.immutable(), pylon.maxBend(), pylon.role(), pylon.boost()));
        if (segments.isEmpty()) {
            segments.add(new SegmentState(false, null));
            segments.add(new SegmentState(false, null));
        } else {
            segments.set(fromNode, new SegmentState(false, null));
            segments.add(fromNode + 1, new SegmentState(reroute, null));
        }
        Issue issue = null;
        SegmentCheck first = check(level, fromNode);
        SegmentCheck second = reroute ? check(level, fromNode + 1) : null;
        if (first.issue() != null) {
            issue = first.issue();
        } else if (second != null && second.issue() != null) {
            issue = second.issue();
        } else {
            segments.get(fromNode).linked = true;
            issue = firstBendIssue(fromNode, fromNode + (reroute ? 2 : 1), fromNode, false);
        }
        if (issue != null) {
            pylons.clear();
            pylons.addAll(beforePylons);
            segments.clear();
            segments.addAll(beforeSegments);
            showRefused(level, node(fromNode), to);
            return LinkOutcome.refused(issue);
        }
        segments.get(fromNode).check = first;
        segments.get(fromNode + 1).check = second;
        pylon.joinRing(worldPosition, ringId(), generation + 1);
        commit(level);
        if (reroute) {
            return new LinkOutcome(LinkResult.REROUTED, null);
        }
        return new LinkOutcome(allLinked() ? LinkResult.CLOSED : LinkResult.LINKED, null);
    }

    /** The first node in {@code [fromNode, toNode]} whose bend is too sharp, judged only where both its segments are linked. */
    @Nullable
    private Issue firstBendIssue(int fromNode, int toNode, int newSegment, boolean newSegmentLinked) {
        int nodes = nodeCount();
        for (int n = fromNode; n <= toNode; n++) {
            int node = Math.floorMod(n, nodes);
            int in = Math.floorMod(node - 1, nodes);
            boolean inLinked = segments.get(in).linked || newSegmentLinked && in == newSegment;
            boolean outLinked = segments.get(node).linked || newSegmentLinked && node == newSegment;
            if (!inLinked || !outLinked || nodes < 3) {
                continue;
            }
            double angle = RingValidator.bend(node(node - 1), node(node), node(node + 1));
            int maxBend = node == 0 ? RingValidator.INJECTOR_MAX_BEND : pylons.get(node - 1).maxBend();
            if (!RingValidator.bendAllowed(angle, maxBend)) {
                return new Issue(Problem.BEND_TOO_SHARP, node(node), angle, maxBend);
            }
        }
        return null;
    }

    /** A pylon of this ring is gone: the ring closes over the gap, with that one segment unlinked. */
    void pylonRemoved(BlockPos pos) {
        int node = nodeIndex(pos);
        if (node <= 0) {
            return;
        }
        lossHint = new BlockPos[]{node(node - 1), pos.immutable()};
        pylons.remove(node - 1);
        if (pylons.isEmpty()) {
            segments.clear();
        } else {
            segments.remove(node);
            segments.set(node - 1, new SegmentState(false, null));
        }
        if (level instanceof ServerLevel serverLevel) {
            commit(serverLevel);
        }
    }

    /** The pylon screen changed a pylon's role or boost level. */
    void pylonConfigured(PylonBlockEntity pylon) {
        int node = nodeIndex(pylon.getBlockPos());
        if (node <= 0) {
            return;
        }
        pylons.set(node - 1, new Pylon(pylon.getBlockPos(), pylon.maxBend(), pylon.role(), pylon.boost()));
        reevaluate();
    }

    /** Takes {@code pos} out of the ring, as if it had been broken, and frees the pylon. */
    void unlinkPylon(PylonBlockEntity pylon) {
        pylonRemoved(pylon.getBlockPos());
        pylon.leaveRing();
    }

    /**
     * The sneak-Wrench ring check: every linked segment whose line is loaded is checked again, then the ring is judged.
     * A segment that crosses an unloaded chunk keeps its last check.
     */
    public RingState checkRing(ServerLevel level) {
        for (int i = 0; i < segments.size(); i++) {
            SegmentState segment = segments.get(i);
            if (!segment.linked) {
                continue;
            }
            SegmentCheck check = check(level, i);
            if (check.issue() == null || check.issue().problem() != Problem.UNLOADED || segment.check == null) {
                segment.check = check;
                segment.dirty = check.issue() != null && check.issue().problem() == Problem.UNLOADED;
            }
        }
        anyDirty = segments.stream().anyMatch(segment -> segment.dirty);
        reevaluate();
        return state;
    }

    /** Leaves every loaded pylon free and forgets the ring; the Injector is being broken. */
    void ringRemoved(ServerLevel level) {
        for (Pylon pylon : pylons) {
            if (level.isLoaded(pylon.pos()) && level.getBlockEntity(pylon.pos()) instanceof PylonBlockEntity entity
                    && entity.servesRing(worldPosition, ringId)) {
                entity.leaveRing();
            }
        }
        AcceleratorRings.get(level).remove(worldPosition);
    }

    private SegmentCheck check(ServerLevel level, int segment) {
        return RingValidator.checkSegment(level, worldPosition, node(segment), node(segment + 1));
    }

    private void commit(ServerLevel level) {
        generation++;
        for (Pylon pylon : pylons) {
            if (level.isLoaded(pylon.pos()) && level.getBlockEntity(pylon.pos()) instanceof PylonBlockEntity entity
                    && entity.servesRing(worldPosition, ringId())) {
                entity.seeGeneration(generation);
            }
        }
        publish(level);
        reevaluate();
    }

    private void publish(ServerLevel level) {
        List<BlockPos> nodes = new ArrayList<>(nodeCount());
        for (int i = 0; i < nodeCount(); i++) {
            nodes.add(node(i));
        }
        AcceleratorRings.get(level).put(worldPosition, nodes, linkedFlags());
    }

    private void reevaluate() {
        evaluateBoth();
        setChanged();
        sync();
        if (isRunning() && !runRing.valid() && level instanceof ServerLevel serverLevel) {
            BlockPos[] exit = lossHint != null ? lossHint : firstBadSegment();
            loseBeam(serverLevel, exit[0], exit[1]);
        }
        lossHint = null;
    }

    /**
     * {@link #state} treats a segment whose line changed as unknown until it is checked again; the run judges the ring
     * on the last checks, so a change that turns out harmless does not lose the beam.
     */
    private void evaluateBoth() {
        MachineStats stats = MachineStats.of(getBlockState().getBlock());
        state = RingValidator.evaluate(worldPosition, pylons,
                segments.stream().map(segment -> new Segment(segment.linked, segment.dirty ? null : segment.check)).toList(), stats);
        runRing = RingValidator.evaluate(worldPosition, pylons,
                segments.stream().map(segment -> new Segment(segment.linked, segment.check)).toList(), stats);
    }

    private BlockPos[] firstBadSegment() {
        for (int i = 0; i < segments.size(); i++) {
            SegmentState segment = segments.get(i);
            if (!segment.linked || segment.check == null || !segment.check.valid()) {
                return new BlockPos[]{node(i), node(i + 1)};
            }
        }
        return new BlockPos[]{worldPosition, pylons.isEmpty() ? worldPosition.north() : node(1)};
    }

    // ---- the run ---------------------------------------------------------------------------------------------------

    private void tickRun(ServerLevel level) {
        long now = level.getGameTime();
        switch (run) {
            case BEAM_LOSS -> {
                if (now >= stateSince + COOLDOWN_TICKS) {
                    setRun(level, runRing.valid() ? RunState.READY : RunState.OPEN);
                }
            }
            case DUMP -> {
                if (now >= stateSince + DUMP_SHOW_TICKS) {
                    setRun(level, runRing.valid() ? RunState.READY : RunState.OPEN);
                }
            }
            case OPEN, READY -> {
                RunState idle = runRing.valid() ? RunState.READY : RunState.OPEN;
                if (idle != run) {
                    setRun(level, idle);
                }
                if (idle == RunState.READY && !stopSignal && now >= nextStartTry) {
                    nextStartTry = now + START_RETRY_TICKS;
                    tryStart(level);
                }
            }
            case SPIN_UP, COLLIDING -> running(level, now);
        }
    }

    private void tryStart(ServerLevel level) {
        if (overheated() || energy().getEnergyStored() < fePerTick() * START_BUFFER_TICKS) {
            return;
        }
        Optional<RecipeHolder<AcceleratorRecipe>> recipe = startableRecipe(level);
        if (recipe.isEmpty()) {
            return;
        }
        recipeId = recipe.get().id();
        beamEnergy = Math.min(keptEnergy, runRing.energyCeiling());
        keptEnergy = 0;
        setRun(level, RunState.SPIN_UP);
    }

    /** The first recipe, by id, this ring can run now: unlocked, within the ring's energy and focus, a detector of its type on the ring, its inputs present. */
    private Optional<RecipeHolder<AcceleratorRecipe>> startableRecipe(ServerLevel level) {
        return level.getRecipeManager().getAllRecipesFor(ModRecipes.ACCELERATOR_TYPE.get()).stream()
                .sorted(Comparator.comparing(holder -> holder.id().toString()))
                .filter(holder -> holder.value().energy() <= runRing.energyCeiling() && holder.value().focus() <= runRing.focus())
                .filter(holder -> inputsPresent(holder.value()))
                .filter(holder -> Stages.isUnlocked(level.getServer(), linkedProgressionId(), holder.value().stage()))
                .filter(holder -> runRing.detectors().stream().anyMatch(pos -> detectorAt(level, pos, holder.value()) != null))
                .findFirst();
    }

    private void running(ServerLevel level, long now) {
        AcceleratorRecipe recipe = currentRecipe(level);
        if (recipe == null || stopSignal) {
            cleanStop(level);
            return;
        }
        if (overheated() || !energy().consume(fePerTick())) {
            loseBeam(level, worldPosition, pylons.isEmpty() ? worldPosition.north() : node(1));
            return;
        }
        if (run == RunState.SPIN_UP) {
            beamEnergy = Math.min(runRing.energyCeiling(), beamEnergy + gainPerTick());
            if (beamEnergy >= recipe.energy()) {
                nextCollision = now + COLLISION_TICKS;
                setRun(level, RunState.COLLIDING);
            } else if (runRing.energyCeiling() < recipe.energy()) {
                cleanStop(level);
            }
            return;
        }
        if (now >= nextCollision) {
            nextCollision = now + COLLISION_TICKS;
            collide(level, recipe);
            if (!inputsPresent(recipe)) {
                cleanStop(level);
            }
        }
    }

    /**
     * One collision at each loaded detector of the recipe's type with room for the results. Inputs are taken and
     * results given in one step per detector (research rule R8); a detector whose chunk is unloaded is idle.
     */
    private void collide(ServerLevel level, AcceleratorRecipe recipe) {
        for (BlockPos pos : runRing.detectors()) {
            DetectorBlockEntity detector = detectorAt(level, pos, recipe);
            if (detector == null || !detector.fits(recipe.results())) {
                continue;
            }
            Optional<int[]> taken = recipe.allocate(contents().subList(0, type().layout().inputs()));
            if (taken.isEmpty() || !fluidPresent(recipe)) {
                return;
            }
            for (int slot = 0; slot < taken.get().length; slot++) {
                if (taken.get()[slot] > 0) {
                    items().extractItem(slot, taken.get()[slot], false);
                }
            }
            recipe.fluid().ifPresent(fluid -> medium.drain(fluid.amount(), IFluidHandler.FluidAction.EXECUTE));
            detector.collect(recipe.results());
            collisions++;
            setChanged();
        }
    }

    @Nullable
    private DetectorBlockEntity detectorAt(ServerLevel level, BlockPos pos, AcceleratorRecipe recipe) {
        if (!detectorLoaded.test(level, pos) || !(level.getBlockEntity(pos) instanceof DetectorBlockEntity detector)) {
            return null;
        }
        return detector.isFormed() && detector.linkedProgressionId() == linkedProgressionId() && detector.detects(recipe.detector()) ? detector : null;
    }

    private boolean inputsPresent(AcceleratorRecipe recipe) {
        return recipe.allocate(contents().subList(0, type().layout().inputs())).isPresent() && fluidPresent(recipe);
    }

    private boolean fluidPresent(AcceleratorRecipe recipe) {
        return recipe.fluid().map(fluid -> fluid.test(medium.getFluid()) && medium.getFluidAmount() >= fluid.amount()).orElse(true);
    }

    @Nullable
    private AcceleratorRecipe currentRecipe(ServerLevel level) {
        if (recipeId == null) {
            return null;
        }
        return level.getRecipeManager().byKey(recipeId)
                .filter(holder -> holder.value() instanceof AcceleratorRecipe)
                .map(holder -> (AcceleratorRecipe) holder.value())
                .orElse(null);
    }

    /** A clean stop: the beam is dumped and half its energy is kept for the next run. */
    private void cleanStop(ServerLevel level) {
        keptEnergy = beamEnergy / 2;
        beamEnergy = 0;
        recipeId = null;
        setRun(level, RunState.DUMP);
    }

    private void loseBeam(ServerLevel level, BlockPos from, BlockPos toward) {
        int range = (int) MachineStats.of(getBlockState().getBlock()).get(MachineStat.BEAM_LOSS_RANGE);
        lastLoss = BeamLoss.fire(level, from, toward, range, owner);
        lossFrom = from.immutable();
        lossTo = toward.immutable();
        beamEnergy = 0;
        keptEnergy = 0;
        recipeId = null;
        setRun(level, RunState.BEAM_LOSS);
    }

    private void setRun(ServerLevel level, RunState next) {
        run = next;
        stateSince = level.getGameTime();
        setChanged();
        sync();
    }

    public boolean isRunning() {
        return run == RunState.SPIN_UP || run == RunState.COLLIDING;
    }

    /** FE per tick while the beam runs: every booster level draws its share. */
    public int fePerTick() {
        return runRing.boostLevels() * (int) MachineStats.of(getBlockState().getBlock()).get(MachineStat.BOOSTER_FE_PER_TICK);
    }

    /** Beam energy added per tick: the boosters' gain per lap spread over a lap of {@code L / 64} seconds. */
    public double gainPerTick() {
        MachineStats stats = MachineStats.of(getBlockState().getBlock());
        double length = runRing.length();
        double perLap = runRing.boostLevels() * stats.get(MachineStat.BOOSTER_GAIN)
                * Math.min(1, length / Math.max(1, stats.get(MachineStat.RING_REFERENCE_LENGTH)));
        return perLap / lapTicks(length);
    }

    public static int lapTicks(double length) {
        return Math.max(1, (int) Math.round(length * 20 / 64));
    }

    public boolean overheated() {
        MachineStats stats = MachineStats.of(getBlockState().getBlock());
        return runRing.boostLevels() > stats.get(MachineStat.FREE_BOOST_LEVELS) + runRing.coolers() * stats.get(MachineStat.COOLER_CAPACITY);
    }

    void setStopSignal(boolean powered) {
        stopSignal = powered;
    }

    /** The first player to link the ring: a lost beam breaks blocks as them, so claims apply. */
    void claimOwner(UUID player) {
        if (owner == null) {
            owner = player;
            setChanged();
        }
    }

    /** Lets a GameTest treat a detector's chunk as unloaded; the server always uses {@code level.isLoaded}. */
    public void detectorLoadedCheck(BiPredicate<ServerLevel, BlockPos> check) {
        detectorLoaded = check;
    }

    public Component runStatus() {
        return Component.translatable("chat.arffornia.accelerator.run_status",
                Component.translatable("chat.arffornia.accelerator.run." + run.name().toLowerCase(Locale.ROOT)),
                Math.round(beamEnergy), Math.round(runRing.energyCeiling()), collisions, fePerTick());
    }

    public RunState runState() {
        return run;
    }

    public double beamEnergy() {
        return beamEnergy;
    }

    public double keptEnergy() {
        return keptEnergy;
    }

    public long collisions() {
        return collisions;
    }

    @Nullable
    public BeamLoss.Outcome lastLoss() {
        return lastLoss;
    }

    public RingState runRing() {
        return runRing;
    }

    public FluidTank medium() {
        return medium;
    }

    @Nullable
    @Override
    public IFluidHandler fluidView(SideMode mode) {
        return mode.allowsInsert() ? medium : null;
    }

    private void showRefused(ServerLevel level, BlockPos from, BlockPos to) {
        refused = new GuideView(from.immutable(), to.immutable(), false);
        refusedUntil = level.getGameTime() + REFUSED_GUIDE_TICKS;
        sync();
    }

    private void sync() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ---- reading ---------------------------------------------------------------------------------------------------

    private int nodeCount() {
        return pylons.size() + 1;
    }

    private BlockPos node(int index) {
        return RingValidator.node(worldPosition, pylons, index);
    }

    /** 0 for the Injector, {@code i} for the {@code i}-th pylon, -1 when {@code pos} is not a node of this ring. */
    public int nodeIndex(BlockPos pos) {
        if (pos.equals(worldPosition)) {
            return 0;
        }
        for (int i = 0; i < pylons.size(); i++) {
            if (pylons.get(i).pos().equals(pos)) {
                return i + 1;
            }
        }
        return -1;
    }

    private boolean[] linkedFlags() {
        boolean[] linked = new boolean[segments.size()];
        for (int i = 0; i < linked.length; i++) {
            linked[i] = segments.get(i).linked;
        }
        return linked;
    }

    private boolean allLinked() {
        return !segments.isEmpty() && segments.stream().allMatch(segment -> segment.linked);
    }

    public RingState ringState() {
        return state;
    }

    public List<BlockPos> pylons() {
        return pylons.stream().map(Pylon::pos).toList();
    }

    public boolean isFormed() {
        return !parts().isEmpty();
    }

    public boolean isLinked(int segment) {
        return segments.get(segment).linked;
    }

    public int generation() {
        return generation;
    }

    /** This ring's identity: an Injector broken and formed again starts a new ring, which its old pylons do not serve. */
    public long ringId() {
        if (ringId == 0) {
            while (ringId == 0) {
                ringId = level != null ? level.random.nextLong() : System.nanoTime();
            }
            setChanged();
        }
        return ringId;
    }

    /** The node before and after {@code pos} in the ring, for the pylon screen. */
    public List<BlockPos> neighbours(BlockPos pos) {
        int node = nodeIndex(pos);
        if (node < 0 || pylons.isEmpty()) {
            return List.of();
        }
        return List.of(node(node - 1), node(node + 1));
    }

    public List<GuideView> guides() {
        return clientGuides;
    }

    public BeamView beam() {
        return clientBeam;
    }

    @Nullable
    public GuideView refusedGuide(long gameTime) {
        return refused != null && gameTime < refusedUntil ? refused : null;
    }

    @Override
    public AABB bounds() {
        AABB box = super.bounds();
        for (GuideView guide : clientGuides) {
            box = box.minmax(new AABB(guide.from())).minmax(new AABB(guide.to()));
        }
        if (refused != null) {
            box = box.minmax(new AABB(refused.to()));
        }
        for (Pylon pylon : pylons) {
            box = box.minmax(new AABB(pylon.pos()));
        }
        return box;
    }

    // ---- saving ----------------------------------------------------------------------------------------------------

    /**
     * Version of the rules a saved segment check was made with. A save from older rules rechecks every linked segment on
     * load; version 1: another team's Detector blocks the beam (decision D9).
     */
    private static final int SEGMENT_RULES = 1;

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag runTag = new CompoundTag();
        runTag.putInt("state", run.ordinal());
        runTag.putDouble("beamEnergy", beamEnergy);
        runTag.putDouble("keptEnergy", keptEnergy);
        if (recipeId != null) {
            runTag.putString("recipe", recipeId.toString());
        }
        runTag.putLong("since", stateSince);
        runTag.putLong("nextCollision", nextCollision);
        runTag.putLong("collisions", collisions);
        if (owner != null) {
            runTag.putUUID("owner", owner);
        }
        runTag.put("medium", medium.writeToNBT(registries, new CompoundTag()));
        tag.put("run", runTag);
        tag.putLong("ringId", ringId);
        tag.putInt("generation", generation);
        ListTag pylonList = new ListTag();
        for (Pylon pylon : pylons) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", pylon.pos().asLong());
            entry.putInt("maxBend", pylon.maxBend());
            entry.putInt("role", pylon.role().ordinal());
            entry.putInt("boost", pylon.boost());
            pylonList.add(entry);
        }
        tag.put("pylons", pylonList);
        ListTag segmentList = new ListTag();
        for (SegmentState segment : segments) {
            CompoundTag entry = new CompoundTag();
            entry.putBoolean("linked", segment.linked);
            entry.putBoolean("dirty", segment.dirty);
            if (segment.check != null) {
                entry.put("check", saveCheck(segment.check));
            }
            segmentList.add(entry);
        }
        tag.put("segments", segmentList);
        tag.putInt("segmentRules", SEGMENT_RULES);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("guides")) {
            loadClient(tag);
            return;
        }
        CompoundTag runTag = tag.getCompound("run");
        run = RunState.values()[Math.floorMod(runTag.getInt("state"), RunState.values().length)];
        beamEnergy = runTag.getDouble("beamEnergy");
        keptEnergy = runTag.getDouble("keptEnergy");
        recipeId = runTag.contains("recipe") ? ResourceLocation.tryParse(runTag.getString("recipe")) : null;
        stateSince = runTag.getLong("since");
        nextCollision = runTag.getLong("nextCollision");
        collisions = runTag.getLong("collisions");
        owner = runTag.hasUUID("owner") ? runTag.getUUID("owner") : null;
        medium.readFromNBT(registries, runTag.getCompound("medium"));
        ringId = tag.getLong("ringId");
        generation = tag.getInt("generation");
        pylons.clear();
        for (Tag element : tag.getList("pylons", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            pylons.add(new Pylon(BlockPos.of(entry.getLong("pos")), entry.getInt("maxBend"), PylonRole.byOrdinal(entry.getInt("role")),
                    Math.clamp(entry.getInt("boost"), PylonBlockEntity.MIN_BOOST, PylonBlockEntity.MAX_BOOST)));
        }
        segments.clear();
        anyDirty = false;
        boolean olderRules = tag.getInt("segmentRules") < SEGMENT_RULES;
        for (Tag element : tag.getList("segments", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            SegmentState segment = new SegmentState(entry.getBoolean("linked"), entry.contains("check") ? loadCheck(entry.getCompound("check")) : null);
            segment.dirty = entry.getBoolean("dirty") || olderRules && segment.linked;
            anyDirty |= segment.dirty;
            segments.add(segment);
        }
        if (segments.size() != (pylons.isEmpty() ? 0 : nodeCount())) {
            segments.clear();
            pylons.forEach(pylon -> segments.add(new SegmentState(false, null)));
            if (!pylons.isEmpty()) {
                segments.add(new SegmentState(false, null));
            }
        }
        noticesRead = false;
        evaluateBoth();
    }

    private static CompoundTag saveCheck(SegmentCheck check) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("length", check.length());
        tag.putLongArray("detectors", check.detectors().stream().mapToLong(BlockPos::asLong).toArray());
        if (check.issue() != null) {
            tag.putInt("problem", check.issue().problem().ordinal());
            tag.putLong("at", check.issue().at().asLong());
            tag.putDouble("value", check.issue().value());
            tag.putDouble("limit", check.issue().limit());
        }
        return tag;
    }

    private static SegmentCheck loadCheck(CompoundTag tag) {
        List<BlockPos> detectors = new ArrayList<>();
        for (long detector : tag.getLongArray("detectors")) {
            detectors.add(BlockPos.of(detector));
        }
        Issue issue = tag.contains("problem")
                ? new Issue(Problem.values()[Math.floorMod(tag.getInt("problem"), Problem.values().length)], BlockPos.of(tag.getLong("at")),
                tag.getDouble("value"), tag.getDouble("limit"))
                : null;
        return new SegmentCheck(issue, tag.getDouble("length"), List.copyOf(detectors), 0);
    }

    /** What the guide renderer needs: each linked segment's ends and whether it is valid, and a refused link in red. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        ListTag guides = new ListTag();
        for (int i = 0; i < segments.size(); i++) {
            SegmentState segment = segments.get(i);
            if (!segment.linked) {
                continue;
            }
            CompoundTag guide = new CompoundTag();
            guide.putLong("from", node(i).asLong());
            guide.putLong("to", node(i + 1).asLong());
            guide.putBoolean("valid", !segment.dirty && segment.check != null && segment.check.valid());
            guides.add(guide);
        }
        tag.put("guides", guides);
        tag.putInt("runState", run.ordinal());
        tag.putLong("runSince", stateSince);
        if (lossFrom != null && lossTo != null) {
            tag.putLong("lossFrom", lossFrom.asLong());
            tag.putLong("lossTo", lossTo.asLong());
        }
        putBeam(tag);
        tag.putLongArray("pylons", pylons.stream().mapToLong(pylon -> pylon.pos().asLong()).toArray());
        if (refused != null && level != null && level.getGameTime() < refusedUntil) {
            tag.putLong("refusedFrom", refused.from().asLong());
            tag.putLong("refusedTo", refused.to().asLong());
            tag.putLong("refusedUntil", refusedUntil);
        }
        return tag;
    }

    private void putBeam(CompoundTag tag) {
        AcceleratorRecipe recipe = level != null && isRunning() ? currentRecipe((ServerLevel) level) : null;
        if (recipe != null) {
            tag.putString("beamDetector", recipe.detector().toString());
            long now = level.getGameTime();
            double gain = gainPerTick();
            double fromNow = beamEnergy / recipe.energy();
            tag.putFloat("spinFrom", (float) Math.clamp(fromNow - gain * (now - stateSince) / recipe.energy(), 0, 1));
            tag.putLong("spinEnd", run == RunState.SPIN_UP && gain > 0 ? now + (long) Math.ceil((recipe.energy() - beamEnergy) / gain) : stateSince);
            tag.putLongArray("detectors", runRing.detectors().stream().mapToLong(BlockPos::asLong).toArray());
        }
        if (run == RunState.BEAM_LOSS && lastLoss != null && lossFrom != null && lossTo != null) {
            BlockPos end = lastLoss.at() != null ? lastLoss.at() : BeamLoss.cell(lossFrom, lossTo, lastLoss.cells());
            tag.putLong("lossEnd", end.asLong());
            tag.putBoolean("lossHit", lastLoss.end() == BeamLoss.End.BROKE || lastLoss.end() == BeamLoss.End.STOPPED);
        }
    }

    private static BeamView readBeam(CompoundTag tag, RunState run, long since) {
        List<BlockPos> detectors = new ArrayList<>();
        for (long pos : tag.getLongArray("detectors")) {
            detectors.add(BlockPos.of(pos));
        }
        return new BeamView(run, since, tag.contains("beamDetector") ? ResourceLocation.tryParse(tag.getString("beamDetector")) : null,
                tag.getFloat("spinFrom"), tag.getLong("spinEnd"), List.copyOf(detectors),
                tag.contains("lossFrom") ? BlockPos.of(tag.getLong("lossFrom")) : null,
                tag.contains("lossEnd") ? BlockPos.of(tag.getLong("lossEnd")) : null, tag.getBoolean("lossHit"));
    }

    private void loadClient(CompoundTag tag) {
        List<GuideView> guides = new ArrayList<>();
        for (Tag element : tag.getList("guides", Tag.TAG_COMPOUND)) {
            CompoundTag guide = (CompoundTag) element;
            guides.add(new GuideView(BlockPos.of(guide.getLong("from")), BlockPos.of(guide.getLong("to")), guide.getBoolean("valid")));
        }
        clientGuides = List.copyOf(guides);
        run = RunState.values()[Math.floorMod(tag.getInt("runState"), RunState.values().length)];
        stateSince = tag.getLong("runSince");
        clientBeam = readBeam(tag, run, stateSince);
        pylons.clear();
        for (long pos : tag.getLongArray("pylons")) {
            pylons.add(new Pylon(BlockPos.of(pos), 0, PylonRole.GUIDE, PylonBlockEntity.MIN_BOOST));
        }
        if (tag.contains("refusedFrom")) {
            refused = new GuideView(BlockPos.of(tag.getLong("refusedFrom")), BlockPos.of(tag.getLong("refusedTo")), false);
            refusedUntil = tag.getLong("refusedUntil");
        } else {
            refused = null;
        }
    }
}
