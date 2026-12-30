package fr.thegostsniperfr.arffornia.block.entity;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.Set;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Collections;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.achievement.Tier;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorClearance;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauLedger;
import fr.thegostsniperfr.arffornia.block.spaceelevator.NoyauPort;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SiteLand;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SiteWakeUps;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevator;
import fr.thegostsniperfr.arffornia.block.spaceelevator.PartLook;
import fr.thegostsniperfr.arffornia.block.spaceelevator.QuayIntake;
import fr.thegostsniperfr.arffornia.block.spaceelevator.SpaceElevatorPartBlock;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.screen.LaunchState;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.rocket.LaunchNews;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementFireworkPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundCargoShotPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.NoyauDeliveries;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.MilestoneAnnouncement;
import fr.thegostsniperfr.arffornia.progression.MergedProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionLinked;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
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
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;


import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class SpaceElevatorBlockEntity extends BlockEntity implements ProgressionLinked, MenuProvider {
    /** Players this close to the site read its news on screen, not in the chat. */
    private static final double WATCH_WITHIN = 160;
    /** A player this near keeps the site's chunk ticking at any simulation distance the game allows. */
    private static final double WAKES_WITHIN = 64;
    /** The refund of an old tower falls at the post. */
    private static final double PICK_UP_WITHIN = 16;
    /** For this long after it leaves its pad the rocket is what everybody looks at. */
    private static final double LIFTOFF_SECONDS = 3;
    /** Raised whenever the site's blocks change shape: an older one is taken down on load, see {@link #tick}. */
    private static final int LAYOUT = 2;
    /** How long until a site looks again for room to grow where chunks were missing. */
    private static final int GROUND_RETRY_TICKS = 200;
    /** Half the side and the height of the towers built before {@link #LAYOUT} 2. */
    private static final int OLD_HALF = 9, OLD_HEIGHT = 55;
    public final ItemStackHandler itemHandler = new ItemStackHandler(70) {
        @Override
        protected void onContentsChanged(int slot) {
            wantsNow = null;
            refreshQuay();
        }
    };
    private final QuayIntake intake = new QuayIntake(this);
    private RocketPad pad = new RocketPad();
    /** The flight the players around were last told of. */
    @Nullable
    private RocketShow toldShow;
    private static final Set<SpaceElevatorBlockEntity> CLIENT_ELEVATORS = Collections.newSetFromMap(new IdentityHashMap<>());
    /** What the clients were last told the quay waits for. */
    private List<Want> shownWants = List.of();
    /** While a goal is handed in, so the crane does not see the hold emptied under it. */
    private boolean handingIn;
    private boolean outdated;
    /** From loading until all its ground was seen: missing blocks are put back, and a site that still has no room to grow does not tell its team again. */
    private boolean justLoaded;
    private boolean isAwake;
    /** {@link Want#of} as it was at {@link #wantsAt}: a pipe asks many times a tick. */
    @Nullable
    private List<Want> wantsNow;
    private long wantsAt;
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
    @Nullable
    private TeamColour colour;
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

    /** The side the quay port at {@code port} opens to, the only one pipes, hoppers and belts reach it through. */
    public Optional<Direction> portFront(BlockPos port) {
        return ElevatorLayout.portFront(pad.level(), ElevatorLayout.toLocal(worldPosition, facing(), port), facing());
    }

    /** Where the quay takes items, in the world. */
    public List<BlockPos> itemPorts() {
        return ElevatorLayout.itemPorts(pad.level()).stream().map(port -> ElevatorLayout.toWorld(worldPosition, facing(), port)).toList();
    }

    /** What the Noyau port took and the website has not counted yet. */
    public NoyauLedger noyau() {
        return noyau;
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
        if (level == null || level.isClientSide()) {
            return shownWants;
        }
        if (wantsNow == null || wantsAt != level.getGameTime()) {
            wantsNow = Want.of(this);
            wantsAt = level.getGameTime();
        }
        return wantsNow;
    }

    /** How much of {@code item} lies here beyond what is asked, left by a goal the team dropped. */
    private int surplus(List<Want> wants, Item item) {
        return countItems(item) - wants.stream().filter(want -> want.item() == item).mapToInt(Want::given).sum();
    }

    public boolean hasSurplus(List<Want> wants) {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            ItemStack stack = itemHandler.getStackInSlot(slot);
            if (!stack.isEmpty() && surplus(wants, stack.getItem()) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Gives {@code player} what nobody asks for, as far as their inventory has room; returns how many items. */
    public int giveSurplusBack(Player player) {
        List<Want> wants = wants();
        int given = 0;
        for (int slot = itemHandler.getSlots() - 1; slot >= 0; slot--) {
            ItemStack stack = itemHandler.getStackInSlot(slot);
            int extra = stack.isEmpty() ? 0 : Math.min(stack.getCount(), surplus(wants, stack.getItem()));
            if (extra > 0) {
                ItemStack out = itemHandler.extractItem(slot, extra, false);
                int taken = out.getCount();
                player.getInventory().add(out);
                given += taken - out.getCount();
                if (!out.isEmpty()) {
                    itemHandler.insertItem(slot, out, false);
                    break;
                }
            }
        }
        return given;
    }

    public RocketPad pad() {
        return pad;
    }

    /** How big the site stands now; it follows the team's stage when there is room. */
    public int level() {
        return pad.level();
    }

    /** Whether a launch is all that is left to do: the whole goal is on the quay and the rocket is there. */
    public boolean isReady() {
        return deliveriesOpen() && !pad.isBusy(level.getGameTime()) && Want.isGoalComplete(wants());
    }

    /** Whether {@code pos} is a block of the launch post: the controller and its console. */
    public boolean isPost(BlockPos pos) {
        return pos.equals(worldPosition) || pos.equals(worldPosition.above());
    }

    /** Something the quay shows may have changed: a delivery, the goal, a build step, the end of a flight. */
    public void refreshQuay() {
        wantsNow = null;
        if (!(level instanceof ServerLevel server) || handingIn || isRemoved()) {
            return;
        }
        setChanged();
        List<Want> wants = wants();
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

    /** Sends the rocket up, and returns what the launch line says of it to a player of the team. */
    private Function<ServerPlayer, Optional<Component>> launchRocket(ServerLevel server, RocketShow.Size size) {
        long wait = pad.launch(size, server.getGameTime());
        Component line = Component.translatable(wait > 0 ? "chat.arffornia.rocket.loading" : "chat.arffornia.rocket.launch." + pad.show().size().getSerializedName(), (wait + 19) / 20);
        // Whoever is there sees the crane, the countdown and the strip.
        Set<ServerPlayer> told = team().stream().filter(mate -> !isWatching(mate)).collect(Collectors.toSet());
        flightChanged();
        return player -> told.contains(player) ? Optional.of(line) : Optional.empty();
    }

    /** Whether the goal described by {@code details} can leave now, or what it waits for; the same on both sides. */
    public LaunchState launchState(@Nullable ArfforniaApiDtos.MilestoneDetails details) {
        if (details == null || level == null) {
            return LaunchState.of(LaunchState.Kind.NO_GOAL);
        }
        if (!deliveriesOpen()) {
            return LaunchState.of(LaunchState.Kind.NOT_BUILT);
        }
        long now = level.getGameTime();
        if (pad.isBusy(now)) {
            return LaunchState.in(LaunchState.Kind.AWAY, pad.awayFor(now));
        }
        if (!areRequirementsMet(details)) {
            return LaunchState.of(LaunchState.Kind.MISSING);
        }
        long loading = pad.loadingLeft(now);
        return loading > 0 ? LaunchState.in(LaunchState.Kind.LOADING, loading) : LaunchState.of(LaunchState.Kind.READY);
    }

    /** The flight as it is now goes to the clients, and this block is called back when the rocket is down again and at the end. */
    public void flightChanged() {
        if (level instanceof ServerLevel server) {
            RocketShow show = pad.show();
            if (show != null && !show.holding() && !show.isOver(server.getGameTime())) {
                // A second tick for the same block is dropped while one is pending, and the end can move earlier.
                server.getBlockTicks().clearArea(new BoundingBox(worldPosition));
                long next = server.getGameTime() < show.seatedTick() ? show.seatedTick() : show.endTick();
                server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, next - server.getGameTime()));
            }
            // A held flight has no end, so a far client would keep it in the sky for good.
            if (show != null && !show.holding() && !show.equals(toldShow) && !show.isOver(server.getGameTime())) {
                LaunchNews.send(server, this, show);
            }
            toldShow = show;
            show();
        }
    }

    /** Just after loading, again until the ground is all there. Returns whether that is done. */
    public boolean wakeUp() {
        ServerLevel server = (ServerLevel) level;
        if (isAwake && !isGroundSeen(server)) {
            return false;
        }
        if (!isAwake) {
            isAwake = true;
            server.getBlockTicks().clearArea(new BoundingBox(worldPosition));
        }
        tick();
        return !justLoaded || isRemoved();
    }

    /** Whether the site as it is, and as it would grow next, can be looked at without loading a chunk. */
    private boolean isGroundSeen(ServerLevel server) {
        return outdated ? isLoaded(server, oldTower())
                : isGroundLoaded(server, Math.max(pad.level(), Math.min(wantedLevel(server), pad.level() + 1))) && !isNeighbourUnseen(server);
    }

    /** Its invisible blocks could not be told from this site's own. */
    private boolean isNeighbourUnseen(ServerLevel server) {
        return PlacedElevators.get(server.getServer()).isUnseenNear(server, worldPosition, 2 * ElevatorLayout.REACH);
    }

    /** The refund drops on the ground: somebody of the team has to be there to pick it up. */
    private boolean isTeamAtTheTower() {
        return !servesATeam() || team().stream()
                .anyMatch(mate -> mate.level() == level && mate.distanceToSqr(Vec3.atCenterOf(worldPosition)) < PICK_UP_WITHIN * PICK_UP_WITHIN);
    }

    /** The rocket down again, the end of a flight, or just after loading. Asked again when it comes too early: a flight can grow on the way. */
    public void tick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (outdated) {
            if (isGroundSeen(server) && isTeamAtTheTower()) {
                takeDownOld();
            }
            return;
        }
        if (justLoaded && phase >= ElevatorPhases.FOUNDATION && isGroundLoaded(server, pad.level()) && !isNeighbourUnseen(server) && servesATeam()) {
            repair(server);
        }
        if (phase >= ElevatorPhases.LAST) {
            openStage(server).ifPresent(pad::stageWas);
            clearThePad(server);
        }
        if (pad.isBusy(server.getGameTime()) || flyForTheStage(server) == RocketPad.Opening.LEAVES) {
            flightChanged();
        } else {
            grow(null);
        }
        // Asked again: the site may just have grown towards ground that is not there.
        justLoaded &= !isGroundSeen(server);
        refreshQuay();
    }

    /** The rocket is a wall again once it is back: whoever walked onto its pad meanwhile would be shut inside. It does not wait for who has no spot. */
    private void clearThePad(ServerLevel server) {
        if (!pad.isRocketThere(server.getGameTime())) {
            return;
        }
        List<ElevatorLayout.Cell> hull = ElevatorLayout.upTo(pad.level(), ElevatorPhases.LAST).stream().filter(cell -> cell.look() == PartLook.HULL).toList();
        ElevatorClearance.apply(ElevatorClearance.plan(server, worldPosition, facing(), pad.level(), hull))
                .forEach(player -> player.displayClientMessage(Component.translatable("chat.arffornia.rocket.moved_off_pad"), true));
    }

    /** Not the tower behind a tutorial plot, nor a plot's own post: those are drawn, or stand alone, without a site. */
    private boolean servesATeam() {
        return linkedProgressionId != ModAttachments.NO_PROGRESSION && !TutorialSandbox.isSandboxId(linkedProgressionId);
    }

    /** The level of the team's stage. */
    private int wantedLevel(ServerLevel server) {
        return openStage(server).map(stage -> Math.clamp(stage - 1L, 0, RocketSite.LAST_LEVEL)).orElse(0);
    }

    /** The stage the team is at, once the website said so. */
    private Optional<Integer> openStage(ServerLevel server) {
        return servesATeam() ? Progressions.find(server.getServer(), linkedProgressionId).filter(ProgressionSnapshot::isKeyedStateKnown).map(progression -> Math.max(1, progression.openStage())) : Optional.empty();
    }

    /** The big flight for a stage that opened, if it is still owed and the rocket is there. */
    private RocketPad.Opening flyForTheStage(ServerLevel server) {
        return phase < ElevatorPhases.LAST ? RocketPad.Opening.NONE : openStage(server).map(stage -> pad.openStage(stage, server.getGameTime())).orElse(RocketPad.Opening.NONE);
    }

    /**
     * Raises the site to the team's stage, one level after the other, as far as there is room; never while a rocket is
     * out. {@code asker} hears what is in the way, or the whole team when nobody asked.
     */
    public void grow(@Nullable ServerPlayer asker) {
        Set<ServerPlayer> moved = new HashSet<>();
        int before = pad.level();
        growAsFarAsPossible(asker, moved);
        if (pad.level() > before) {
            announce(0, pad.level(), moved, null);
        }
    }

    private void growAsFarAsPossible(@Nullable ServerPlayer asker, Set<ServerPlayer> moved) {
        if (!(level instanceof ServerLevel server) || phase < ElevatorPhases.LAST || pad.isBusy(server.getGameTime()) || TutorialSandbox.isSandboxId(linkedProgressionId)) {
            return;
        }
        int wanted = wantedLevel(server);
        while (pad.level() < wanted) {
            int next = pad.level() + 1;
            if (!isGroundLoaded(server, next) || isNeighbourUnseen(server)) {
                if (!justLoaded) {
                    server.scheduleTick(worldPosition, getBlockState().getBlock(), GROUND_RETRY_TICKS);
                }
                return;
            }
            // Compared with the world, not with the present level: what that one only painted, the next may fill.
            List<ElevatorLayout.Cell> changed = ElevatorLayout.upTo(next, ElevatorPhases.LAST).stream()
                    .filter(cell -> cell.isPart() && level.getBlockState(worldOf(cell)) != SpaceElevatorPartBlock.of(cell, facing())).toList();
            List<BlockPos> places = changed.stream().map(this::worldOf).toList();
            List<SpaceElevatorBlockEntity> others = otherElevatorsNear();
            List<BlockPos> blocked = places.stream().filter(pos -> !mayRaise(others, pos)).toList();
            Component problem = SiteLand.problem(server, linkedProgressionId, asker, places).orElse(null);
            if (problem == null && !blocked.isEmpty()) {
                BlockPos first = blocked.getFirst();
                problem = Component.translatable("chat.arffornia.space_elevator.grow_blocked", blocked.size(), first.getX(), first.getY(), first.getZ());
            }
            ElevatorClearance.Plan clearance = problem != null ? null : ElevatorClearance.plan(server, worldPosition, facing(), next, changed);
            if (clearance != null && !clearance.possible()) {
                BlockPos at = clearance.stuck().blockPosition();
                problem = Component.translatable("chat.arffornia.space_elevator.grow_occupied", clearance.stuck().getDisplayName(), at.getX(), at.getY(), at.getZ());
            }
            if (problem != null) {
                if (asker != null) {
                    asker.sendSystemMessage(problem.copy().withStyle(ChatFormatting.YELLOW));
                } else if (!justLoaded) {
                    // A card: the launch that just ended had its line of chat.
                    ClientboundTeamNewsPacket news = new ClientboundTeamNewsPacket(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()),
                            Component.translatable("toast.arffornia.site_blocked.title"), List.of(problem));
                    team().forEach(mate -> PacketDistributor.sendToPlayer(mate, news));
                }
                return;
            }
            moved.addAll(ElevatorClearance.apply(clearance));
            resize(next);
        }
    }

    /** Whether every chunk under the site of {@code siteLevel} is there, so that looking at it loads nothing. */
    private boolean isGroundLoaded(ServerLevel server, int siteLevel) {
        return isLoaded(server, ElevatorLayout.footprint(worldPosition, facing(), siteLevel));
    }

    private static boolean isLoaded(ServerLevel server, BoundingBox ground) {
        return server.hasChunksAt(ground.minX(), ground.minZ(), ground.maxX(), ground.maxZ());
    }

    /** Free, or already a block of this site. */
    private boolean mayRaise(List<SpaceElevatorBlockEntity> others, BlockPos pos) {
        return ElevatorSite.isFree(level, pos) || level.getBlockState(pos).is(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get()) && !coveredByAnother(others, pos);
    }

    /**
     * Makes the site's own blocks match its level again after a stop in the middle of a growth: what is missing is put
     * back wherever nothing else took its place and no other team claimed the land, and what another level left is cleared.
     */
    private void repair(ServerLevel server) {
        List<SpaceElevatorBlockEntity> others = otherElevatorsNear();
        List<ElevatorLayout.Cell> missing = ElevatorLayout.upTo(pad.level(), phase).stream()
                .filter(cell -> cell.isPart() && level.getBlockState(worldOf(cell)) != SpaceElevatorPartBlock.of(cell, facing()) && mayRaise(others, worldOf(cell))).toList();
        boolean isAllOurs = SiteLand.problem(server, linkedProgressionId, null, missing.stream().map(this::worldOf).toList()).isEmpty();
        missing.stream().filter(cell -> isAllOurs || SiteLand.problem(server, linkedProgressionId, null, List.of(worldOf(cell))).isEmpty())
                .forEach(cell -> level.setBlock(worldOf(cell), SpaceElevatorPartBlock.of(cell, facing()), Block.UPDATE_ALL));
        for (int other = 0; other <= RocketSite.LAST_LEVEL; other++) {
            for (ElevatorLayout.Cell cell : ElevatorLayout.upTo(other, ElevatorPhases.LAST)) {
                BlockPos pos = worldOf(cell);
                if (cell.isPart() && !ElevatorLayout.isPart(pad.level(), phase, cell.local()) && !cell.local().equals(ElevatorLayout.consoleLocal())
                        && server.isLoaded(pos) && !coveredByAnother(others, pos)) {
                    clearPart(pos);
                }
            }
        }
    }

    /**
     * Tells of a build step or of a bigger site, once: a notification for {@code builder} and for the team around the
     * site, and to all of it when the site grew by itself; a line of chat for the rest of the team after a build step,
     * and a word to anybody else who was moved.
     */
    private void announce(int builtPhase, int grownTo, Set<ServerPlayer> moved, @Nullable ServerPlayer builder) {
        Component line = Component.translatable("chat.arffornia.space_elevator.built", builder == null ? getDisplayName() : builder.getDisplayName(),
                ElevatorPhases.name(builtPhase), builtPhase, ElevatorPhases.LAST);
        Set<ServerPlayer> told = new HashSet<>();
        for (ServerPlayer mate : team()) {
            told.add(mate);
            if (builtPhase == 0 || mate == builder || isWatching(mate)) {
                PacketDistributor.sendToPlayer(mate, new ClientboundSiteNoticePacket(builtPhase, grownTo, moved.contains(mate)));
            } else {
                mate.sendSystemMessage(line.copy().withStyle(ChatFormatting.GREEN));
            }
        }
        moved.stream().filter(player -> !told.contains(player))
                .forEach(player -> player.displayClientMessage(Component.translatable("chat.arffornia.space_elevator.moved_aside"), true));
    }

    /** Whether {@code player} sees the site for themselves. */
    private boolean isWatching(ServerPlayer player) {
        return player.level() == level && player.distanceToSqr(Vec3.atCenterOf(worldPosition)) < WATCH_WITHIN * WATCH_WITHIN;
    }

    /** Swaps the blocks of the present level for those of {@code next}, without asking whether there is room. */
    public void resize(int next) {
        for (ElevatorLayout.Cell cell : ElevatorLayout.upTo(pad.level(), ElevatorPhases.LAST)) {
            if (cell.isPart() && !ElevatorLayout.isPart(next, ElevatorPhases.LAST, cell.local())) {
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
    private BoundingBox oldTower() {
        return BoundingBox.fromCorners(ElevatorLayout.toWorld(worldPosition, facing(), new BlockPos(-OLD_HALF, 0, 0)),
                ElevatorLayout.toWorld(worldPosition, facing(), new BlockPos(OLD_HALF, OLD_HEIGHT - 1, 2 * OLD_HALF)));
    }

    private void takeDownOld() {
        Arffornia.LOGGER.warn("The Space Elevator at {} predates the rocket: it is taken down and refunded.", worldPosition);
        level.destroyBlock(worldPosition, true);
    }

    /** The team's players online; nobody in a tutorial plot. */
    private List<ServerPlayer> team() {
        return !(level instanceof ServerLevel server) || TutorialSandbox.isSandboxId(linkedProgressionId) ? List.of()
                : server.getServer().getPlayerList().getPlayers().stream().filter(player -> Progressions.activeProgressionOf(player) == linkedProgressionId).toList();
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
            if (level instanceof ServerLevel server && flyForTheStage(server) != RocketPad.Opening.NONE) {
                flightChanged();
            }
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
        LaunchState state = launchState(cachedMilestoneDetails);
        if (state.kind() == LaunchState.Kind.AWAY) {
            player.sendSystemMessage(Component.translatable("chat.arffornia.rocket.away", state.secondsLeft()).withStyle(ChatFormatting.YELLOW));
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
        List<ItemStack> goods = goods(details);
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

        Function<ServerPlayer, Optional<Component>> flight = mate -> Optional.empty();
        if (phase >= ElevatorPhases.LAST) {
            flight = launchRocket((ServerLevel) level, size);
        } else {
            PacketDistributor.sendToPlayersNear((ServerLevel) level, null, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), WATCH_WITHIN, new ClientboundCargoShotPacket(worldPosition, goods));
            Set<ServerPlayer> team = Set.copyOf(team());
            Component line = Component.translatable("chat.arffornia.rocket.cargo_shot");
            flight = mate -> team.contains(mate) ? Optional.of(line) : Optional.empty();
        }
        MilestoneAnnouncement.broadcast(server, player.getDisplayName(), milestoneKey, details.name(), flight);
        return result;
    }

    /** One of each item the goal takes, for whoever watches it leave. */
    private static List<ItemStack> goods(ArfforniaApiDtos.MilestoneDetails details) {
        return details.requirements().stream().map(asked -> requiredItem(asked.itemId())).filter(Objects::nonNull).distinct()
                .limit(ClientboundCargoShotPacket.MOST_GOODS).map(ItemStack::new).toList();
    }

    private MilestoneResult launchInSandbox(ServerPlayer player, String milestoneKey) {
        consumeRequirements();
        MilestoneResult result = TutorialSandbox.deliver(player, milestoneKey);
        cachedMilestoneDetails = null;
        setChanged();
        showFireworks(3);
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

    /**
     * A stage opened for the team: its rocket flies for it now, or as soon as the flight under way is over. The site grows
     * once that rocket is back. A site that is not loaded, or not finished, finds out by itself, see {@link #tick}.
     */
    public static void stageOpened(MinecraftServer server, long progressionId, int previousStage) {
        loaded(server, progressionId).filter(elevator -> elevator.phase >= ElevatorPhases.LAST).ifPresent(elevator -> {
            ServerLevel level = (ServerLevel) elevator.level;
            elevator.pad.stageWas(previousStage);
            if (elevator.handingIn) {
                // The goal that opens the stage has not left yet: its own flight becomes the big one, see launch.
                return;
            }
            RocketPad.Opening opening = elevator.flyForTheStage(level);
            elevator.flightChanged();
            if (opening == RocketPad.Opening.LEAVES || opening == RocketPad.Opening.WAITS) {
                elevator.openStage(level).ifPresent(stage -> {
                    long seconds = (elevator.pad.untilStageLiftoff(stage, level.getGameTime()) + 19) / 20;
                    Component line = Component.translatable("chat.arffornia.rocket.stage." + opening.name().toLowerCase(Locale.ROOT), stage, seconds).withStyle(ChatFormatting.GOLD);
                    elevator.team().forEach(mate -> mate.sendSystemMessage(line));
                });
            }
        });
    }

    /** Whether {@code player} hears of {@code stage} at a lift-off that is on its way, or that the site they stand at will start once it is loaded. */
    public static boolean holdsStageNews(ServerPlayer player, long progressionId, int stage) {
        PlacedElevators placed = PlacedElevators.get(player.server);
        SpaceElevatorBlockEntity elevator = loaded(player.server, progressionId).orElse(null);
        if (elevator != null && elevator.isAwake) {
            return elevator.phase >= ElevatorPhases.LAST && elevator.pad.holdsNews(stage, elevator.level.getGameTime());
        }
        return placed.phaseOf(progressionId) >= ElevatorPhases.LAST
                && placed.first(progressionId).filter(at -> at.dimension() == player.level().dimension() && at.pos().closerToCenterThan(player.position(), WAKES_WITHIN)).isPresent();
    }

    /** Whether the big flight of the team's rocket is lifting off right now. */
    public static boolean isStageLiftingOff(MinecraftServer server, long progressionId) {
        return loaded(server, progressionId).filter(elevator -> {
            RocketShow show = elevator.pad.show();
            double since = show == null ? -1 : show.seconds(elevator.level.getGameTime()) - show.timing().liftoff;
            return show != null && show.size() == RocketShow.Size.STAGE && since >= 0 && since < LIFTOFF_SECONDS;
        }).isPresent();
    }

    /** The whole site stands: the rocket is there and flies. */
    public boolean isPowered() {
        return phase >= ElevatorPhases.LAST;
    }

    /**
     * The phases standing in the world. Unlike {@link #phase()}, a tutorial plot's compact Elevator counts as unbuilt
     * here: the plot has no room for the tower, so it is not drawn there.
     */
    public boolean isRocketOnPad() {
        return level == null || pad.isRocketThere(level.getGameTime());
    }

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
            if (!mayRaise(others, pos)) {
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
            player.sendSystemMessage((blocked.size() == 1
                    ? Component.translatable("chat.arffornia.space_elevator.build_blocked_one", ElevatorPhases.name(next), first.getX(), first.getY(), first.getZ())
                    : Component.translatable("chat.arffornia.space_elevator.build_blocked", ElevatorPhases.name(next),
                            blocked.size(), first.getX(), first.getY(), first.getZ())).withStyle(ChatFormatting.YELLOW));
            return BuildStatus.BLOCKED;
        }
        Optional<Component> land = TutorialSandbox.isSandboxId(linkedProgressionId) ? Optional.empty()
                : SiteLand.problem((ServerLevel) level, linkedProgressionId, player, ElevatorLayout.cells(next).stream().map(this::worldOf).toList());
        if (land.isPresent()) {
            player.sendSystemMessage(land.get().copy().withStyle(ChatFormatting.YELLOW));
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
        Set<ServerPlayer> moved = ElevatorClearance.apply(clearance);
        raise(next);
        phase = next;
        if (phase >= ElevatorPhases.LAST && level instanceof ServerLevel server) {
            openStage(server).ifPresent(pad::stageWas);
        }
        if (paidByPlayer) {
            paidPhases |= 1 << next;
        }
        int before = pad.level();
        growAsFarAsPossible(player, moved);
        announce(next, pad.level() > before ? pad.level() : 0, moved, player);
        refreshQuay();
        show();
        if (level instanceof ServerLevel serverLevel) {
            PlacedElevators.get(serverLevel.getServer()).setPhase(GlobalPos.of(level.dimension(), worldPosition), next);
        }
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 0.8F + 0.1F * next);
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
        if (outdated) {
            BlockPos.betweenClosedStream(oldTower()).filter(pos -> !pos.equals(worldPosition.above()) && !coveredByAnother(others, pos)).forEach(this::clearPart);
        }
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

    /**
     * Bursts above the launch post, as particles on the clients. A firework entity starts between the blocks of the
     * post once the quay is built, explodes there at once and hurts who stands around.
     */
    private void showFireworks(int count) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        RandomSource random = server.random;
        for (int i = 0; i < count; i++) {
            PacketDistributor.sendToPlayersTrackingChunk(server, new ChunkPos(worldPosition), new ClientboundAchievementFireworkPacket(
                    worldPosition.getX() + 0.5 + random.triangle(0, 3), worldPosition.getY() + 8 + random.nextInt(4), worldPosition.getZ() + 0.5 + random.triangle(0, 3),
                    Tier.values()[random.nextInt(Tier.values().length)].id()));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag pTag, HolderLookup.Provider pRegistries) {
        super.saveAdditional(pTag, pRegistries);

        pTag.put("inventory", itemHandler.serializeNBT(pRegistries));
        pTag.putLong("linkedProgressionId", linkedProgressionId);
        // An old tower that still waits for its ground is one for the next load too.
        pTag.putInt("layout", outdated ? 0 : LAYOUT);
        pTag.put("rocket", RocketPad.CODEC.encodeStart(NbtOps.INSTANCE, pad).getOrThrow());
        pTag.putInt("phase", phase);
        pTag.putInt("paidPhases", paidPhases);
        if (colour != null) {
            pTag.putString("colour", colour.getSerializedName());
        }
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
        this.colour = TeamColour.CODEC.byName(pTag.getString("colour"));
        this.outdated = this.phase > ElevatorPhases.KIT && pTag.getInt("layout") != LAYOUT;
        this.pad = !pTag.contains("rocket") ? new RocketPad() : RocketPad.CODEC.parse(NbtOps.INSTANCE, pTag.get("rocket"))
                .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the rocket of the Space Elevator at {}: {}", worldPosition, error))
                .orElseGet(RocketPad::new);
        // Everyone was told when it left.
        this.toldShow = pad.show();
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

    @Override
    public long linkedProgression() {
        return linkedProgressionId;
    }

    @Override
    public void linkToProgression(long progressionId) {
        this.linkedProgressionId = progressionId;
        setChanged();
    }

    /** What the rocket and the pennant wear. */
    public TeamColour colour() {
        return colour != null ? colour : TeamColour.firstOf(linkedProgressionId, List.of());
    }

    public void paint(TeamColour wanted) {
        colour = wanted;
        if (level instanceof ServerLevel server) {
            PlacedElevators.get(server.getServer()).setColour(GlobalPos.of(server.dimension(), worldPosition), wanted);
            show();
        }
    }

    /** A new site, or one from before the colours, wears what no other team does. */
    public void takeFirstColour() {
        if (colour == null && servesATeam() && level instanceof ServerLevel server) {
            paint(PlacedElevators.get(server.getServer()).freeColour(linkedProgressionId));
        }
    }

    /** The ones this client has received, for the rocket's renderer. */
    public static Set<SpaceElevatorBlockEntity> clientElevators() {
        return CLIENT_ELEVATORS;
    }

    /** A client leaves a world without unloading its chunks: nothing else would take them off the list. */
    public static void forgetClientElevators() {
        CLIENT_ELEVATORS.clear();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // The game calls this a tick late: a chunk may have come and gone in between, and its rocket would stay for good.
        if (level.isClientSide() && !isRemoved()) {
            CLIENT_ELEVATORS.add(this);
        }
        if (level instanceof ServerLevel serverLevel) {
            MergedProgressions.loaded(serverLevel, this);
            Progressions.ensureKnown(serverLevel.getServer(), linkedProgressionId);
            takeFirstColour();
            if (!noyau.isEmpty()) {
                NoyauDeliveries.waiting(this);
            }
            forgetPortLookups();
            justLoaded = true;
            isAwake = false;
            // Not now: neighbours of a loading chunk may not be there yet.
            SiteWakeUps.loaded(this);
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
            SiteWakeUps.unloaded(this);
        }
    }

    /** Ports are plain blocks, maybe in other chunks than the controller: pipes beside them must look it up again. */
    private void forgetPortLookups() {
        itemPorts().forEach(level::invalidateCapabilities);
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