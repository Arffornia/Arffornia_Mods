package fr.thegostsniperfr.arffornia.block.entity;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.CapsuleIntake;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ConsoleLever;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorClearance;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauLedger;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauPort;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SpaceElevatorBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity {
    public final ItemStackHandler itemHandler = new ItemStackHandler(70);
    private final CapsuleIntake capsule = new CapsuleIntake(this);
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
    private long lastLaunchGameTime = Long.MIN_VALUE;
    public static final int LAUNCH_EVENT = 1;
    /** A stage of the team opened; the parameter is the stage. Plays the arrival of that stage's field ring. */
    public static final int STAGE_EVENT = 2;
    private static final String ANIMATIONS = "state";
    /** About half a second, so the hoops ease from one animation into the next instead of snapping. */
    private static final int BLEND_TICKS = 10;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.space_elevator.idle");
    private static final RawAnimation UNPOWERED = RawAnimation.begin().thenLoop("animation.space_elevator.unpowered");
    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    /** The tick the animation stopped on while the camera is far, or -1 while it plays. Client only. */
    private double frozenTick = -1;
    /** The tick this Elevator was first drawn, or -1. Client only. */
    private double drawnSince = -1;
    /** The render tick the last launch reached this client. Client only. */
    private double leverThrownTick;

    public enum BuildStatus { BUILT, COMPLETE, NOT_SERVING, MISSING, BLOCKED, OCCUPIED }

    public SpaceElevatorBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.SPACE_ELEVATOR_BE.get(), pPos, pBlockState);
    }

    public IItemHandler getAutomationItemHandler() {
        return this.capsule;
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
        signalLaunch();

        int stageNumber = details.stageNumber() != null ? details.stageNumber() : 1;
        for (int i = 0; i < stageNumber; i++) {
            spawnFirework();
        }
        return result;
    }

    private MilestoneResult launchInSandbox(ServerPlayer player, String milestoneKey) {
        consumeRequirements();
        MilestoneResult result = TutorialSandbox.deliver(player, milestoneKey);
        cachedMilestoneDetails = null;
        setChanged();
        signalLaunch();
        for (int i = 0; i < 3; i++) {
            spawnFirework();
        }
        return result;
    }

    private void signalLaunch() {
        level.blockEvent(worldPosition, getBlockState().getBlock(), LAUNCH_EVENT, 0);
    }

    /** Reaches every tracking client, so the renderer can play the launch animation from {@link #lastLaunchGameTime()}. */
    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == STAGE_EVENT) {
            if (level != null && level.isClientSide()) {
                stageUpAnimation(param).ifPresent(name -> triggerAnim(ANIMATIONS, name));
            }
            return true;
        }
        if (id != LAUNCH_EVENT) {
            return super.triggerEvent(id, param);
        }
        if (level != null) {
            lastLaunchGameTime = level.getGameTime();
            if (level.isClientSide()) {
                leverThrownTick = RenderUtil.getCurrentTick();
                triggerAnim(ANIMATIONS, "launch");
            }
        }
        return true;
    }

    /** Tells the team's loaded Elevator that {@code stage} opened, so nearby clients play its field ring arriving. */
    public static void stageOpened(MinecraftServer server, long progressionId, int stage) {
        PlacedElevators.get(server).first(progressionId).ifPresent(at -> {
            ServerLevel placedIn = server.getLevel(at.dimension());
            if (placedIn != null && placedIn.isLoaded(at.pos()) && placedIn.getBlockEntity(at.pos()) instanceof SpaceElevatorBlockEntity elevator) {
                placedIn.blockEvent(at.pos(), elevator.getBlockState().getBlock(), STAGE_EVENT, stage);
            }
        });
    }

    /** The model has a field ring for stages 2 to 5. */
    private static java.util.Optional<String> stageUpAnimation(int stage) {
        return stage >= 2 && stage <= 5 ? java.util.Optional.of("stage_up_" + stage) : java.util.Optional.empty();
    }

    /** Powered once the crown stands: the hoops turn and the lights come on. */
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
     * Stops the animation on its current pose while {@code frozen}, and lets it play on when it is not. Client only.
     * It first plays past the opening blend, or a tower first seen from afar would stay in the bind pose.
     */
    public void freezeAnimation(boolean frozen) {
        double now = RenderUtil.getCurrentTick();
        if (drawnSince < 0) {
            drawnSince = now;
        }
        if (!frozen) {
            frozenTick = -1;
        } else if (frozenTick < 0 && now - drawnSince > BLEND_TICKS) {
            frozenTick = now;
        }
    }

    @Override
    public double getTick(Object blockEntity) {
        return frozenTick >= 0 ? frozenTick : RenderUtil.getCurrentTick();
    }

    /**
     * One controller, so a change of animation blends over {@link #BLEND_TICKS}. It always plays an animation: the
     * model's bind pose shows the lightning rings at full size.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<SpaceElevatorBlockEntity> controller = new AnimationController<>(this, ANIMATIONS, BLEND_TICKS,
                state -> state.setAndContinue(isPowered() ? IDLE : UNPOWERED));
        controller.triggerableAnim("launch", RawAnimation.begin().thenPlay("animation.space_elevator.launch"));
        for (int stage = 2; stage <= 5; stage++) {
            String name = "stage_up_" + stage;
            controller.triggerableAnim(name, RawAnimation.begin().thenPlay("animation.space_elevator." + name));
        }
        controllers.add(controller);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }

    /** {@link Long#MIN_VALUE} until a delivery launched since this block entity loaded. */
    public long lastLaunchGameTime() {
        return lastLaunchGameTime;
    }

    /**
     * The console lever's lean ({@link ConsoleLever}) at {@code partialTick} past the current tick. A client times it on
     * its render clock: its game time is rewound by the server's time packets when the server lags.
     */
    public float leverLean(float partialTick) {
        if (level == null || lastLaunchGameTime == Long.MIN_VALUE) {
            return ConsoleLever.REST_DEGREES;
        }
        if (level.isClientSide()) {
            return ConsoleLever.lean(RenderUtil.getCurrentTick() - leverThrownTick);
        }
        return ConsoleLever.lean(level.getGameTime() - lastLaunchGameTime + partialTick);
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
        return ElevatorLayout.inFootprint(ElevatorLayout.toLocal(worldPosition, facing(), pos));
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
        return ElevatorSite.elevatorsNear(level, worldPosition, 2 * ElevatorLayout.DEPTH).stream().filter(other -> other != this).toList();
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
        ElevatorClearance.Plan clearance = ElevatorClearance.plan((ServerLevel) level, worldPosition, facing(), ElevatorLayout.cells(next));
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
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
        for (ElevatorLayout.Cell cell : ElevatorLayout.cells(buildPhase)) {
            BlockPos pos = ElevatorLayout.toWorld(worldPosition, facing(), cell.local());
            level.setBlock(pos, SpaceElevatorPartBlock.of(cell.look()), Block.UPDATE_ALL);
        }
        forgetPortLookups();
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
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
            for (ElevatorLayout.Cell cell : ElevatorLayout.cells(built)) {
                BlockPos pos = ElevatorLayout.toWorld(worldPosition, facing(), cell.local());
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
        phase = ElevatorPhases.KIT;
        paidPhases = 0;
        forgetPortLookups();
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

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            Progressions.ensureKnown(serverLevel.getServer(), linkedProgressionId);
            if (!noyau.isEmpty()) {
                NoyauDeliveries.waiting(this);
            }
            forgetPortLookups();
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel) {
            if (!noyau.isEmpty()) {
                NoyauDeliveries.handOverOnceWritten(this);
            }
            forgetPortLookups();
        }
    }

    /** Ports are plain blocks, maybe in other chunks than the controller: pipes beside them must look it up again. */
    private void forgetPortLookups() {
        level.invalidateCapabilities(ElevatorLayout.toWorld(worldPosition, facing(), ElevatorLayout.CAPSULE_PORT));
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
        return saveWithoutMetadata(pRegistries);
    }

    @Nullable
    public ArfforniaApiDtos.MilestoneDetails getCachedMilestoneDetails() {
        return cachedMilestoneDetails;
    }

    public void setCachedMilestoneDetails(@Nullable ArfforniaApiDtos.MilestoneDetails d) {
        this.cachedMilestoneDetails = d;
    }
}