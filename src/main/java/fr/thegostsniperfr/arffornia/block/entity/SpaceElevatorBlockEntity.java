package fr.thegostsniperfr.arffornia.block.entity;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.Set;
import java.util.IdentityHashMap;
import java.util.Collections;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorClearance;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauLedger;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauPort;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.QuayIntake;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.progression.NoyauDeliveries;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.MilestoneAnnouncement;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class SpaceElevatorBlockEntity extends BlockEntity implements MenuProvider {
    /** Raised whenever the site's blocks change shape: an older one is taken down on load, see {@link #tick}. */
    private static final int LAYOUT = 2;
    /** Half the side and the height of the towers built before {@link #LAYOUT} 2. */
    private static final int OLD_HALF = 9, OLD_HEIGHT = 55;
    public final ItemStackHandler itemHandler = new ItemStackHandler(70) {
        @Override
        protected void onContentsChanged(int slot) {
            refreshQuay();
        }
    };
    private final QuayIntake intake = new QuayIntake(this);
    private RocketPad pad = new RocketPad();
    private static final Set<SpaceElevatorBlockEntity> CLIENT_ELEVATORS = Collections.newSetFromMap(new IdentityHashMap<>());
    /** What the clients were last told the quay waits for. */
    private List<Want> shownWants = List.of();
    /** While a goal is handed in, so the crane does not see the hold emptied under it. */
    private boolean handingIn;
    private boolean outdated;
    private final NoyauPort noyauPort = new NoyauPort(this);
    private final NoyauLedger noyau = new NoyauLedger();
    @Nullable
    public ArfforniaApiDtos.MilestoneDetails cachedMilestoneDetails;
    private long linkedProgressionId = ModAttachments.NO_PROGRESSION;
    private static final long PLACE_CLICK_ECHO_TICKS = 10;
    @Nullable
    private UUID placedBy;
    private long placedAt = Long.MIN_VALUE;
    private int phase = ElevatorPhases.KIT;
    /**
     * One bit per phase built from materials the player delivered. A phase the tutorial bot or {@link #assumeBuilt}
     * raised is not set, so dismantling never refunds what nobody paid.
     */
    private int paidPhases = 0;
    public enum BuildStatus { BUILT, COMPLETE, NOT_SERVING, MISSING, BLOCKED, OCCUPIED }

    public SpaceElevatorBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.SPACE_ELEVATOR_BE.get(), pPos, pBlockState);
    }

    public QuayIntake intake() {
        return this.intake;
    }

    public NoyauPort noyauHandler() {
        return noyauPort;
    }

    /** What the Noyau port took and the website has not counted yet. */
    public NoyauLedger noyau() {
        return noyau;
    }

    public BlockPos noyauPort() {
        return ElevatorLayout.toWorld(worldPosition, facing(), ElevatorLayout.NOYAU_PORT);
    }

    /** The website answered for one delivery: counted, or refused and then given back through the storage. */
    public void settleDelivery(String id, boolean isRefused) {
        List<NoyauLedger.Batch> settled = noyau.all().stream().filter(batch -> batch.id().equals(id)).toList();
        noyau.remove(settled::contains);
        setChanged();
        for (NoyauLedger.Batch batch : isRefused ? settled : List.<NoyauLedger.Batch>of()) {
            Item item = requiredItem(batch.delivery().item());
            for (int left = item == null ? 0 : batch.delivery().count(); left > 0; ) {
                ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
                left -= stack.getCount();
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY() + 1, worldPosition.getZ(),
                        ItemHandlerHelper.insertItemStacked(itemHandler, stack, false));
            }
        }
    }

    public void forgetDeliveries() {
        noyau.remove(batch -> true);
        setChanged();
    }

    public int countItems(Item item) {
        int count = 0;

        for (int i = 0; i < itemHandler.getSlots(); i++) {
            if (itemHandler.getStackInSlot(i).is(item)) {
                count += itemHandler.getStackInSlot(i).getCount();
            }
        }

        return count;
    }

    public boolean areRequirementsMet(@Nullable ArfforniaApiDtos.MilestoneDetails details) {
        if (details == null || details.requirements() == null || details.requirements().isEmpty()) {
            return false;
        }

        for (ArfforniaApiDtos.MilestoneRequirement requirement : details.requirements()) {
            Item requiredItem = requiredItem(requirement.itemId());
            if (requiredItem == null || countItems(requiredItem) < requirement.amount()) {
                return false;
            }
        }

        return true;
    }

    /**
     * The item a requirement names, or null when the id is unknown or only reaches an item through a registry alias:
     * a retired id such as {@code arffornia:crafter_block} resolves to a crafting table, which must not pay for it.
     */
    @Nullable
    public static Item requiredItem(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) return null;
        Item item = BuiltInRegistries.ITEM.get(id);
        return BuiltInRegistries.ITEM.getKey(item).equals(id) ? item : null;
    }

    /** What the quay waits for: exact on the server, as last told on the client. */
    public List<Want> wants() {
        return level != null && !level.isClientSide() ? Want.of(this) : shownWants;
    }

    public RocketPad pad() {
        return pad;
    }

    /** How big the site stands now; it follows the team's stage when there is room. */
    public int level() {
        return pad.level();
    }

    /** Whether the launch post may be pulled: the whole goal is on the quay. */
    public boolean isReady() {
        return deliveriesOpen() && Want.isGoalComplete(wants());
    }

    /** Whether {@code pos} is a block of the launch post, which answers like the controller. */
    public boolean isPost(BlockPos pos) {
        BlockPos local = ElevatorLayout.toLocal(worldPosition, facing(), pos);
        return local.getX() >= 0 && local.getX() <= 1 && Math.abs(local.getZ()) <= 1 && local.getY() >= 0 && local.getY() <= 5;
    }

    /** Something the quay shows may have changed: a delivery, the goal, a build step, the end of a flight. */
    public void refreshQuay() {
        if (!(level instanceof ServerLevel server) || handingIn || isRemoved()) {
            return;
        }
        setChanged();
        List<Want> wants = Want.of(this);
        boolean isLoaded = pad.goal(phase >= ElevatorPhases.LAST && Want.isGoalComplete(wants), server.getGameTime());
        if (isLoaded || !wants.equals(shownWants)) {
            shownWants = wants;
            show();
        }
    }

    private void show() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The Elevator of {@code progressionId}, when its chunk is loaded. */
    public static Optional<SpaceElevatorBlockEntity> loaded(MinecraftServer server, long progressionId) {
        return PlacedElevators.get(server).first(progressionId).map(at -> {
            ServerLevel placedIn = server.getLevel(at.dimension());
            return placedIn != null && placedIn.isLoaded(at.pos()) && placedIn.getBlockEntity(at.pos()) instanceof SpaceElevatorBlockEntity elevator ? elevator : null;
        });
    }

    private void launchRocket(RocketShow.Size size) {
        if (phase < ElevatorPhases.LAST || !(level instanceof ServerLevel server)) {
            return;
        }
        long now = server.getGameTime();
        long wait = pad.launch(size, now);
        tellTeam(Component.translatable(wait < 0 ? "chat.arffornia.rocket.queued" : wait > 0 ? "chat.arffornia.rocket.loading"
                : "chat.arffornia.rocket.launch." + size.getSerializedName(), (wait + 19) / 20));
        flightChanged();
    }

    /** The flight as it is now goes to the clients, and this block is called back at its end. */
    public void flightChanged() {
        if (level instanceof ServerLevel server) {
            RocketShow show = pad.show();
            if (show != null && !show.holding() && !show.isOver(server.getGameTime())) {
                // A second tick for the same block is dropped while one is pending, and the end can move earlier.
                server.getBlockTicks().clearArea(new BoundingBox(worldPosition));
                server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, show.endTick() - server.getGameTime()));
            }
            show();
        }
    }

    /** The end of a flight, or just after loading. Asked again when it comes too early: a flight can grow on the way. */
    public void tick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (outdated) {
            takeDownOld();
            return;
        }
        if (pad.settle(server.getGameTime())) {
            tellTeam(Component.translatable("chat.arffornia.rocket.loading", RocketPad.LOADING_TICKS / 20));
        }
        if (pad.isBusy(server.getGameTime())) {
            flightChanged();
        } else {
            grow(null);
        }
        refreshQuay();
    }

    /**
     * Raises the site to the team's stage, one level after the other, as far as there is room; never while a rocket is
     * out. {@code asker} hears what is in the way, or the whole team when nobody asked.
     */
    public void grow(@Nullable ServerPlayer asker) {
        if (!(level instanceof ServerLevel server) || phase < ElevatorPhases.LAST || pad.isBusy(server.getGameTime()) || TutorialSandbox.isSandboxId(linkedProgressionId)) {
            return;
        }
        int wanted = Progressions.find(server.getServer(), linkedProgressionId).map(progression -> Math.clamp(progression.openStage() - 1L, 0, RocketSite.LAST_LEVEL)).orElse(0);
        while (pad.level() < wanted) {
            int next = pad.level() + 1;
            List<ElevatorLayout.Cell> cells = ElevatorLayout.upTo(next, ElevatorPhases.LAST);
            List<ElevatorLayout.Cell> added = cells.stream().filter(cell -> !ElevatorLayout.isCell(pad.level(), ElevatorPhases.LAST, cell.local())).toList();
            List<BlockPos> blocked = added.stream().map(this::worldOf).filter(pos -> !ElevatorSite.isFree(level, pos)).toList();
            Component problem = null;
            if (!blocked.isEmpty()) {
                BlockPos first = blocked.getFirst();
                problem = Component.translatable("chat.arffornia.space_elevator.grow_blocked", blocked.size(), first.getX(), first.getY(), first.getZ());
            }
            ElevatorClearance.Plan clearance = problem != null ? null : ElevatorClearance.plan(server, worldPosition, facing(), next, added);
            if (clearance != null && !clearance.possible()) {
                BlockPos at = clearance.stuck().blockPosition();
                problem = Component.translatable("chat.arffornia.space_elevator.grow_occupied", clearance.stuck().getDisplayName(), at.getX(), at.getY(), at.getZ());
            }
            if (problem != null) {
                Component line = problem.copy().withStyle(ChatFormatting.YELLOW);
                if (asker != null) {
                    asker.sendSystemMessage(line);
                } else {
                    tellTeam(line);
                }
                return;
            }
            ElevatorClearance.apply(clearance);
            resize(next);
            tellTeam(Component.translatable("chat.arffornia.space_elevator.grown." + next).withStyle(ChatFormatting.GREEN));
        }
    }

    /** Swaps the blocks of the present level for those of {@code next}, without asking whether there is room. */
    public void resize(int next) {
        for (ElevatorLayout.Cell cell : ElevatorLayout.upTo(pad.level(), ElevatorPhases.LAST)) {
            if (!ElevatorLayout.isCell(next, ElevatorPhases.LAST, cell.local())) {
                clearPart(worldOf(cell));
            }
        }
        pad.setLevel(next);
        for (int built = ElevatorPhases.FOUNDATION; built <= ElevatorPhases.LAST; built++) {
            raise(built);
        }
        show();
    }

    private void clearPart(BlockPos pos) {
        if (level.getBlockState(pos).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get())) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private BlockPos worldOf(ElevatorLayout.Cell cell) {
        return ElevatorLayout.toWorld(worldPosition, facing(), cell.local());
    }

    /** A tower of the shape before the rocket: gone, with everything it cost given back. */
    private void takeDownOld() {
        Arffornia.LOGGER.warn("The Space Elevator at {} predates the rocket: it is taken down and refunded.", worldPosition);
        BlockPos.betweenClosedStream(ElevatorLayout.toWorld(worldPosition, facing(), new BlockPos(-OLD_HALF, 0, 0)),
                ElevatorLayout.toWorld(worldPosition, facing(), new BlockPos(OLD_HALF, OLD_HEIGHT - 1, 2 * OLD_HALF)))
                .filter(pos -> !pos.equals(worldPosition.above())).forEach(this::clearPart);
        level.destroyBlock(worldPosition, true);
    }

    private void tellTeam(Component line) {
        if (level instanceof ServerLevel server && !TutorialSandbox.isSandboxId(linkedProgressionId)) {
            server.getServer().getPlayerList().getPlayers().stream()
                    .filter(player -> Progressions.activeProgressionOf(player) == linkedProgressionId).forEach(player -> player.sendSystemMessage(line));
        }
    }

    public void consumeRequirements() {
        if (cachedMilestoneDetails == null) return;

        for (ArfforniaApiDtos.MilestoneRequirement requirement : cachedMilestoneDetails.requirements()) {
            Item requiredItem = requiredItem(requirement.itemId());
            if (requiredItem == null) continue;
            int amountToConsume = requirement.amount();

            for (int i = 0; i < itemHandler.getSlots(); i++) {
                if (amountToConsume <= 0) break;
                if (itemHandler.getStackInSlot(i).is(requiredItem)) {
                    amountToConsume -= itemHandler.extractItem(i, amountToConsume, false).getCount();
                }
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.arffornia.space_elevator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int pContainerId, Inventory pPlayerInventory, Player pPlayer) {
        return new SpaceElevatorMenu(pContainerId, pPlayerInventory, this);
    }

    /** @return what the launch did, or null when nothing was attempted (not built far enough, requirements not met, no milestone, not serving) */
    @Nullable
    public MilestoneResult launch(ServerPlayer player) {
        handingIn = true;
        try {
            return handIn(player);
        } finally {
            handingIn = false;
            refreshQuay();
        }
    }

    @Nullable
    private MilestoneResult handIn(ServerPlayer player) {
        if (level == null || level.isClientSide()) {
            return null;
        }
        if (!deliveriesOpen()) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.build_first",
                    ElevatorPhases.name(ElevatorPhases.DELIVERY_PHASE)).withStyle(ChatFormatting.YELLOW));
            return null;
        }
        if (!areRequirementsMet(this.cachedMilestoneDetails))
            return null;

        final ArfforniaApiDtos.MilestoneDetails details = this.cachedMilestoneDetails;
        if (details == null) {
            Arffornia.LOGGER.error("Launch triggered at {} but milestone details were not cached.", getBlockPos());
            return null;
        }

        final long progressionId = this.linkedProgressionId;
        final String milestoneKey = details.key();
        MinecraftServer server = player.server;
        if (milestoneKey == null || !MachineProgressions.checkUse(player, progressionId)) {
            return null;
        }
        if (TutorialSandbox.isSandboxId(progressionId)) {
            return launchInSandbox(player, milestoneKey);
        }
        boolean doneByRowId = Progressions.find(server, progressionId).map(snapshot -> snapshot.isCompleted(details.id())).orElse(false);
        MilestoneResult result = doneByRowId
                ? MilestoneResult.ALREADY_DONE
                : ProgressionEventSender.refusal(server, progressionId, milestoneKey).orElse(MilestoneResult.COMPLETED);
        // Asked before the delivery is counted: afterwards the stage may already be open.
        RocketShow.Size size = sizeOf(server, progressionId, milestoneKey, details);
        if (result.isCompleted()) {
            consumeRequirements();
            result = ProgressionEventSender.milestoneCompleted(server, progressionId, milestoneKey, player.getUUID());
        }
        if (!result.isCompleted()) {
            ProgressionModel model = ProgressionModels.current(server);
            String language = player.clientInformation().language();
            player.sendSystemMessage(result.message(details.name(), key -> model.titleOf(key, language)));
            return result;
        }
        Progressions.recordCompleted(server, progressionId, details.id());
        setChanged();

        MilestoneAnnouncement.broadcast(server, player.getDisplayName(), milestoneKey, details.name());
        if (phase >= ElevatorPhases.LAST) {
            launchRocket(size);
        } else {
            for (int i = 0; i < 2; i++) {
                spawnFirework();
            }
        }
        return result;
    }

    private MilestoneResult launchInSandbox(ServerPlayer player, String milestoneKey) {
        consumeRequirements();
        MilestoneResult result = TutorialSandbox.deliver(player, milestoneKey);
        cachedMilestoneDetails = null;
        setChanged();
        for (int i = 0; i < 3; i++) {
            spawnFirework();
        }
        return result;
    }

    /** The biggest flight for what opens a stage, a big one for a goal that asked for a lot or that much depends on. */
    private RocketShow.Size sizeOf(MinecraftServer server, long progressionId, String milestoneKey, ArfforniaApiDtos.MilestoneDetails details) {
        boolean opensStage = Progressions.find(server, progressionId).map(ProgressionSnapshot::module)
                .filter(module -> module.isDelivered() && module.milestonesMissing() == 1).isPresent();
        if (opensStage) {
            return RocketShow.Size.STAGE;
        }
        long dependents = ProgressionModels.current(server).milestones().values().stream().filter(rule -> rule.requires().contains(milestoneKey)).count();
        int items = details.requirements() == null ? 0 : details.requirements().size();
        return items >= 3 || dependents >= 2 ? RocketShow.Size.GOAL : RocketShow.Size.ORDINARY;
    }

    /** {@code stage} opened for the team: its rocket flies the big flight, and the site grows once it is back. */
    public static void stageOpened(MinecraftServer server, long progressionId) {
        loaded(server, progressionId).filter(elevator -> elevator.phase >= ElevatorPhases.LAST).ifPresent(elevator -> {
            elevator.pad.stageOpened(elevator.level.getGameTime());
            elevator.flightChanged();
        });
    }

    /** The whole site stands: the rocket is there and flies. */
    public boolean isPowered() {
        return phase >= ElevatorPhases.LAST;
    }

    /**
     * The phases standing in the world. Unlike {@link #phase()}, a tutorial plot's compact Elevator counts as unbuilt
     * here: the plot has no room for the tower, so it is not drawn there.
     */
    public int builtPhase() {
        return phase;
    }

    /**
     * How far the Elevator is built. In a tutorial plot the tour's compact Elevator stands for a finished one: the plot
     * has no room for the tower and the tour teaches the delivery, not the build.
     */
    public int phase() {
        return TutorialSandbox.isSandboxId(linkedProgressionId) ? ElevatorPhases.LAST : phase;
    }

    /** Decision G2: milestone deliveries open at {@link ElevatorPhases#DELIVERY_PHASE}. */
    public boolean deliveriesOpen() {
        return phase() >= ElevatorPhases.DELIVERY_PHASE;
    }

    /** Whether the Noyau module may be fed (G2). */
    public boolean acceptsModules() {
        return phase() >= ElevatorPhases.MODULE_PHASE;
    }

    public Direction facing() {
        return getBlockState().hasProperty(SpaceElevator.FACING) ? getBlockState().getValue(SpaceElevator.FACING) : Direction.NORTH;
    }

    /** Whether {@code pos} lies inside this Elevator's footprint, the controller and console included. */
    public boolean covers(BlockPos pos) {
        BlockPos local = ElevatorLayout.toLocal(worldPosition, facing(), pos);
        return local.equals(BlockPos.ZERO) || local.equals(ElevatorLayout.consoleLocal()) || ElevatorLayout.isCell(pad.level(), phase, local);
    }

    /** What the next phase still needs, item by item, from what the storage holds; empty once the Elevator is finished. */
    public List<ElevatorPhases.Cost> stillNeeded() {
        if (phase() >= ElevatorPhases.LAST) {
            return List.of();
        }
        List<ElevatorPhases.Cost> missing = new ArrayList<>();
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(phase() + 1)) {
            int lacking = cost.count() - countItems(cost.item());
            if (lacking > 0) {
                missing.add(new ElevatorPhases.Cost(cost.item(), lacking));
            }
        }
        return missing;
    }

    /** Where the next phase would go and something solid is in the way. */
    public List<BlockPos> blockedCells() {
        if (level == null || phase() >= ElevatorPhases.LAST) {
            return List.of();
        }
        List<BlockPos> blocked = new ArrayList<>();
        List<SpaceElevatorBlockEntity> others = otherElevatorsNear();
        for (ElevatorLayout.Cell cell : ElevatorLayout.cells(phase() + 1)) {
            BlockPos pos = ElevatorLayout.toWorld(worldPosition, facing(), cell.local());
            boolean ownPart = level.getBlockState(pos).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()) && !coveredByAnother(others, pos);
            if (!ElevatorSite.isFree(level, pos) && !ownPart) {
                blocked.add(pos);
            }
        }
        return blocked;
    }

    private List<SpaceElevatorBlockEntity> otherElevatorsNear() {
        return ElevatorSite.elevatorsNear(level, worldPosition, 2 * ElevatorLayout.REACH).stream().filter(other -> other != this).toList();
    }

    private static boolean coveredByAnother(List<SpaceElevatorBlockEntity> others, BlockPos pos) {
        return others.stream().anyMatch(other -> other.covers(pos));
    }

    /**
     * Builds the next phase from the storage: consumes its materials and raises its blocks. Refused, with the reason
     * told to {@code player}, while a material is short or a block stands in the way.
     */
    public BuildStatus buildNextPhase(ServerPlayer player) {
        return buildNextPhase(player, true);
    }

    /** Builds the next phase like {@link #buildNextPhase}, from materials the tutorial bot put in: never refunded. */
    public BuildStatus buildNextPhaseUnpaid(ServerPlayer player) {
        return buildNextPhase(player, false);
    }

    private BuildStatus buildNextPhase(ServerPlayer player, boolean paidByPlayer) {
        if (level == null || level.isClientSide() || phase() >= ElevatorPhases.LAST) {
            return BuildStatus.COMPLETE;
        }
        if (!MachineProgressions.checkUse(player, linkedProgressionId)) {
            return BuildStatus.NOT_SERVING;
        }
        int next = phase() + 1;
        List<ElevatorPhases.Cost> missing = stillNeeded();
        if (!missing.isEmpty()) {
            ElevatorPhases.Cost first = missing.getFirst();
            player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.build_missing", ElevatorPhases.name(next),
                    first.count(), first.item().getDescription()).withStyle(ChatFormatting.YELLOW));
            return BuildStatus.MISSING;
        }
        List<BlockPos> blocked = blockedCells();
        if (!blocked.isEmpty()) {
            BlockPos first = blocked.getFirst();
            player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.build_blocked", ElevatorPhases.name(next),
                    blocked.size(), first.getX(), first.getY(), first.getZ()).withStyle(ChatFormatting.YELLOW));
            return BuildStatus.BLOCKED;
        }
        ElevatorClearance.Plan clearance = ElevatorClearance.plan((ServerLevel) level, worldPosition, facing(), 0, ElevatorLayout.cells(next));
        if (!clearance.possible()) {
            BlockPos at = clearance.stuck().blockPosition();
            player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.build_occupied", ElevatorPhases.name(next),
                    clearance.stuck().getDisplayName(), at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.YELLOW));
            return BuildStatus.OCCUPIED;
        }
        for (ElevatorPhases.Cost cost : ElevatorPhases.cost(next)) {
            consume(cost.item(), cost.count());
        }
        ElevatorClearance.apply(clearance);
        raise(next);
        phase = next;
        if (paidByPlayer) {
            paidPhases |= 1 << next;
        }
        showPost();
        grow(player);
        refreshQuay();
        show();
        if (level instanceof ServerLevel serverLevel) {
            PlacedElevators.get(serverLevel.getServer()).setPhase(GlobalPos.of(level.dimension(), worldPosition), next);
        }
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 0.8F + 0.1F * next);
        player.sendSystemMessage(Component.translatable("chat.arffornia.space_elevator.built", ElevatorPhases.name(next), next, ElevatorPhases.LAST)
                .withStyle(ChatFormatting.GREEN));
        TriggerBus.fire(player, TriggerEvent.of("elevator_built", Map.of("phase", next)).at(worldPosition));
        return BuildStatus.BUILT;
    }

    private void raise(int buildPhase) {
        for (ElevatorLayout.Cell cell : ElevatorLayout.cells(pad.level(), buildPhase)) {
            BlockPos pos = worldOf(cell);
            BlockState raised = cell.isPart() ? SpaceElevatorPartBlock.of(cell, facing()) : Blocks.AIR.defaultBlockState();
            // A film of paint on the ground only clears the grass that would stick out of it.
            if (level.getBlockState(pos) != raised && (cell.isPart() || !level.getBlockState(pos).isAir() && ElevatorSite.isFree(level, pos))) {
                level.setBlock(pos, raised, Block.UPDATE_ALL);
            }
        }
        forgetPortLookups();
    }

    /** From the first build step on, the model draws the launch post in place of the kit's console. */
    private void showPost() {
        boolean isBuilt = phase >= ElevatorPhases.FOUNDATION;
        if (getBlockState().getValue(SpaceElevator.BUILT) != isBuilt) {
            level.setBlock(worldPosition, getBlockState().setValue(SpaceElevator.BUILT, isBuilt), Block.UPDATE_ALL);
        }
    }

    private void consume(Item item, int count) {
        int left = count;
        for (int i = 0; i < itemHandler.getSlots() && left > 0; i++) {
            if (itemHandler.getStackInSlot(i).is(item)) {
                left -= itemHandler.extractItem(i, left, false).getCount();
            }
        }
    }

    /** Marks phases as standing without materials or blocks: GameTests of delivery, and scenes. */
    public void assumeBuilt(int builtPhase) {
        this.phase = builtPhase;
        this.paidPhases &= phasesUpTo(builtPhase);
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            PlacedElevators.get(serverLevel.getServer()).setPhase(GlobalPos.of(level.dimension(), worldPosition), builtPhase);
            showPost();
            refreshQuay();
            show();
        }
    }

    /**
     * Takes the built phases down while the controller is removed, and returns what was paid for them, so a team can
     * move its Elevator (Satisfactory refunds dismantled buildings).
     */
    public List<ItemStack> dismantle() {
        if (level == null || level.isClientSide()) {
            return List.of();
        }
        NoyauDeliveries.handOverNow(this);
        List<SpaceElevatorBlockEntity> others = otherElevatorsNear();
        for (int built = ElevatorPhases.LAST; built >= ElevatorPhases.FOUNDATION; built--) {
            if (built > phase) {
                continue;
            }
            for (ElevatorLayout.Cell cell : ElevatorLayout.cells(pad.level(), built)) {
                BlockPos pos = worldOf(cell);
                if (level.getBlockState(pos).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()) && !coveredByAnother(others, pos)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        List<ItemStack> refund = new ArrayList<>();
        for (int paid = ElevatorPhases.FOUNDATION; paid <= phase; paid++) {
            if ((paidPhases & 1 << paid) == 0) {
                continue;
            }
            for (ElevatorPhases.Cost cost : ElevatorPhases.cost(paid)) {
                int left = cost.count();
                while (left > 0) {
                    int stack = Math.min(left, cost.item().getDefaultMaxStackSize());
                    refund.add(new ItemStack(cost.item(), stack));
                    left -= stack;
                }
            }
        }
        forgetPortLookups();
        phase = ElevatorPhases.KIT;
        paidPhases = 0;
        pad = new RocketPad();
        return refund;
    }

    private static int phasesUpTo(int lastPhase) {
        return (1 << lastPhase + 1) - 1;
    }

    private void spawnFirework() {
        if (this.level == null || this.level.isClientSide()) return;

        ItemStack fireworkStack = new ItemStack(Items.FIREWORK_ROCKET);
        RandomSource random = this.level.random;

        FireworkExplosion.Shape shape = FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)];
        IntArrayList colors = new IntArrayList();
        for (int i = 0; i < 1 + random.nextInt(4); i++) {
            colors.add(DyeColor.byId(random.nextInt(16)).getFireworkColor());
        }

        IntArrayList fadeColors = new IntArrayList();
        if (random.nextBoolean()) {
            for (int i = 0; i < 1 + random.nextInt(3); i++) {
                fadeColors.add(DyeColor.byId(random.nextInt(16)).getFireworkColor());
            }
        }

        FireworkExplosion explosion = new FireworkExplosion(shape, colors, fadeColors, true, true);

        Fireworks fireworks = new Fireworks((byte) (1 + random.nextInt(3)), List.of(explosion));

        fireworkStack.set(DataComponents.FIREWORKS, fireworks);

        FireworkRocketEntity fireworkEntity = new FireworkRocketEntity(this.level,
                this.worldPosition.getX() + 0.5,
                this.worldPosition.getY() + 2.5,
                this.worldPosition.getZ() + 0.5,
                fireworkStack);

        this.level.addFreshEntity(fireworkEntity);
    }


    @Override
    protected void saveAdditional(CompoundTag pTag, HolderLookup.Provider pRegistries) {
        super.saveAdditional(pTag, pRegistries);

        pTag.put("inventory", itemHandler.serializeNBT(pRegistries));
        pTag.putLong("linkedProgressionId", linkedProgressionId);
        pTag.putInt("layout", LAYOUT);
        pTag.put("rocket", RocketPad.CODEC.encodeStart(NbtOps.INSTANCE, pad).getOrThrow());
        pTag.putInt("phase", phase);
        pTag.putInt("paidPhases", paidPhases);
        if (!noyau.isEmpty()) {
            pTag.put("noyau", NoyauLedger.CODEC.encodeStart(NbtOps.INSTANCE, noyau.all()).getOrThrow());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag pTag, HolderLookup.Provider pRegistries) {
        super.loadAdditional(pTag, pRegistries);

        if (pTag.contains("inventory")) {
            // Create a temporary handler to load the potentially outdated saved data.
            ItemStackHandler savedHandler = new ItemStackHandler();
            savedHandler.deserializeNBT(pRegistries, pTag.getCompound("inventory"));

            // Copy items from the loaded data into our correctly-sized handler.
            // This prevents an out-of-bounds error if the saved inventory was smaller.
            int limit = Math.min(savedHandler.getSlots(), this.itemHandler.getSlots());
            for (int i = 0; i < limit; i++) {
                this.itemHandler.setStackInSlot(i, savedHandler.getStackInSlot(i));
            }
        }

        if (pTag.contains("linkedProgressionId")) {
            this.linkedProgressionId = pTag.getLong("linkedProgressionId");
        }
        this.phase = Math.clamp(pTag.getInt("phase"), ElevatorPhases.KIT, ElevatorPhases.LAST);
        this.paidPhases = pTag.getInt("paidPhases") & phasesUpTo(this.phase);
        this.outdated = this.phase > ElevatorPhases.KIT && pTag.getInt("layout") != LAYOUT;
        this.pad = !pTag.contains("rocket") ? new RocketPad() : RocketPad.CODEC.parse(NbtOps.INSTANCE, pTag.get("rocket"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the rocket of the Space Elevator at {}: {}", worldPosition, error))
                .orElseGet(RocketPad::new);
        if (pTag.contains("wants")) {
            this.shownWants = Want.CODEC.listOf().parse(pRegistries.createSerializationContext(NbtOps.INSTANCE), pTag.get("wants")).result().orElse(List.of());
        }
        noyau.load(!pTag.contains("noyau") ? List.of() : NoyauLedger.CODEC.parse(NbtOps.INSTANCE, pTag.get("noyau"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the Noyau deliveries of the Space Elevator at {}: {}", worldPosition, error))
                .orElse(List.of()));
    }

    public void markPlaced(UUID placer, long gameTime) {
        this.placedBy = placer;
        this.placedAt = gameTime;
    }

    /**
     * The click that placed the block can repeat onto it once the hand is empty (a held or lagging right click), which
     * opened the Elevator over whatever the tutorial asked next.
     */
    public boolean isPlacementClickEcho(UUID user, long gameTime) {
        return user.equals(placedBy) && gameTime - placedAt < PLACE_CLICK_ECHO_TICKS;
    }

    public void linkToProgression(long progressionId) {
        this.linkedProgressionId = progressionId;
        setChanged();
    }

    /** The ones this client has received, for the rocket's renderer. */
    public static Set<SpaceElevatorBlockEntity> clientElevators() {
        return CLIENT_ELEVATORS;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level.isClientSide()) {
            CLIENT_ELEVATORS.add(this);
        }
        if (level instanceof ServerLevel serverLevel) {
            Progressions.ensureKnown(serverLevel.getServer(), linkedProgressionId);
            if (!noyau.isEmpty()) {
                NoyauDeliveries.waiting(this);
            }
            forgetPortLookups();
            // Not now: neighbours of a loading chunk may not be there yet.
            serverLevel.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        CLIENT_ELEVATORS.remove(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        CLIENT_ELEVATORS.remove(this);
        if (level instanceof ServerLevel) {
            if (!noyau.isEmpty()) {
                NoyauDeliveries.handOverOnceWritten(this);
            }
            forgetPortLookups();
        }
    }

    /** Ports are plain blocks, maybe in other chunks than the controller: pipes beside them must look it up again. */
    private void forgetPortLookups() {
        ElevatorLayout.itemPorts(pad.level()).forEach(port -> level.invalidateCapabilities(ElevatorLayout.toWorld(worldPosition, facing(), port)));
        level.invalidateCapabilities(noyauPort());
    }

    public long getLinkedProgressionId() {
        return this.linkedProgressionId;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider pRegistries) {
        CompoundTag tag = saveWithoutMetadata(pRegistries);
        // Everybody around gets this: what is stored and what waits for the website is nobody else's business.
        tag.remove("inventory");
        tag.remove("noyau");
        tag.put("wants", Want.CODEC.listOf().encodeStart(pRegistries.createSerializationContext(NbtOps.INSTANCE), shownWants).getOrThrow());
        return tag;
    }

    @Nullable
    public ArfforniaApiDtos.MilestoneDetails getCachedMilestoneDetails() {
        return cachedMilestoneDetails;
    }

    public void setCachedMilestoneDetails(@Nullable ArfforniaApiDtos.MilestoneDetails d) {
        this.cachedMilestoneDetails = d;
        refreshQuay();
    }
}