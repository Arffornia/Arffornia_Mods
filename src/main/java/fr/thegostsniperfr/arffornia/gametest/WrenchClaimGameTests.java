package fr.thegostsniperfr.arffornia.gametest;

import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import me.desht.pneumaticcraft.common.network.PacketModWrenchBlock;
import mekanism.common.item.ItemConfigurator;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.crate.StageKeyLedger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * A wrench in another team's FTB Chunks claim needs the claim's break right: sneak-wrenching never hands the visitor
 * the owner's machine, through the block-use event (Mekanism and AE2, with the claim open to interaction) or through
 * PneumaticCraft's own wrench packet (default claim). The owner still dismantles their own machine with the same wrench.
 * One batch per test: a claim covers a whole chunk, which tests of the same batch would share.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class WrenchClaimGameTests {
    private static final TicketType<ChunkPos> BORDER_TICKET = TicketType.create("arffornia_border_test", Comparator.comparingLong(ChunkPos::toLong), 3000);
    private static final AtomicInteger LANES = new AtomicInteger();
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);

    private WrenchClaimGameTests() {
    }

    @GameTest(template = "platform", batch = "wrench_claim_mekanism")
    public static void aVisitorCannotDismantleAMekanismMachineInAClaimOpenToInteraction(GameTestHelper helper) {
        Block cube = block("mekanism:basic_energy_cube");
        assertOnlyTheOwnerDismantles(helper, "mek", true, cube, "mekanism:configurator", (player, wrench) ->
                ((ItemConfigurator) wrench.getItem()).setMode(wrench, player, ItemConfigurator.ConfiguratorMode.WRENCH),
                WrenchClaimGameTests::sneakUse);
    }

    @GameTest(template = "platform", batch = "wrench_claim_ae2")
    public static void aVisitorCannotDismantleAnAe2MachineInAClaimOpenToInteraction(GameTestHelper helper) {
        assertOnlyTheOwnerDismantles(helper, "ae2", true, block("ae2:inscriber"), "ae2:certus_quartz_wrench", (player, wrench) -> {
        }, WrenchClaimGameTests::sneakUse);
    }

    @GameTest(template = "platform", batch = "wrench_claim_pneumaticcraft")
    public static void aVisitorCannotDismantleAPneumaticCraftMachineInADefaultClaim(GameTestHelper helper) {
        assertOnlyTheOwnerDismantles(helper, "pnc", false, block("pneumaticcraft:air_compressor"), "create:wrench", (player, wrench) -> {
        }, (h, player) -> PacketModWrenchBlock.handle(
                PacketModWrenchBlock.forSide(h.absolutePos(MACHINE), InteractionHand.MAIN_HAND, Direction.UP), contextOf(player)));
    }

    /** {@code openToInteraction}: the claim lets everyone right-click, so FTB Chunks lets the block-use event through. */
    private static void assertOnlyTheOwnerDismantles(GameTestHelper helper, String name, boolean openToInteraction, Block machine, String wrenchId,
                                                     BiConsumer<FakePlayer, ItemStack> prepare,
                                                     BiConsumer<GameTestHelper, FakePlayer> wrench) {
        Claim claim = Claim.of(helper, name + "_owner");
        boolean keptForVisitor;
        boolean dismantledByOwner;
        try {
            if (openToInteraction) {
                claim.team.setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PUBLIC);
            }
            FakePlayer visitor = holding(known(helper, name + "_visitor"), stack(wrenchId), prepare);
            FakePlayer owner = holding(claim.owner, stack(wrenchId), prepare);
            helper.setBlock(MACHINE, machine);

            wrench.accept(helper, visitor);
            keptForVisitor = helper.getBlockState(MACHINE).is(machine);
            wrench.accept(helper, owner);
            dismantledByOwner = !helper.getBlockState(MACHINE).is(machine);
        } finally {
            claim.release();
        }

        helper.assertTrue(keptForVisitor, "the machine stays in the claim for a visitor");
        helper.assertTrue(dismantledByOwner, "the owner dismantles it with the same wrench");
        helper.succeed();
    }

    /** Growing is placing blocks: another team's claim beside the site keeps it as it is, and the team hears why. */
    @GameTest(template = "platform_elevator_grown", batch = "elevator_claim")
    public static void aSiteDoesNotGrowIntoAnotherTeamsClaim(GameTestHelper helper) {
        long team = GameTestIds.next();
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, team);
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.grownSite(helper, player, team, 2);
        BlockPos added = ElevatorLayout.upTo(1, ElevatorPhases.LAST).stream().filter(cell -> cell.isPart() && !ElevatorLayout.isCell(0, ElevatorPhases.LAST, cell.local()))
                .map(ElevatorLayout.Cell::local).findFirst().orElseThrow();
        Claim claim = Claim.of(helper, "site_neighbour", SpaceElevatorBuildGameTests.world(helper, elevator, added));
        try {
            elevator.grow(player);
            helper.assertTrue(elevator.level() == 0, "the site stays out of the claim, got level " + elevator.level());
        } finally {
            claim.release();
        }
        elevator.grow(player);
        helper.assertTrue(elevator.level() == 1, "it grows once the claim is gone, got " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** The end of a flight finds nobody online and the post on land nobody claimed: the claim beside it is still the team's. */
    @GameTest(template = "platform_elevator_grown", batch = "elevator_own_claim")
    public static void aSiteGrowsIntoItsOwnTeamsClaimWithNobodyOnline(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 2);
        BlockPos added = ElevatorLayout.upTo(1, ElevatorPhases.LAST).stream().filter(cell -> cell.isPart() && !ElevatorLayout.isCell(0, ElevatorPhases.LAST, cell.local()))
                .map(ElevatorLayout.Cell::local).max(Comparator.comparingInt(BlockPos::getZ)).orElseThrow();
        Claim claim = Claim.of(helper, "site_owner", SpaceElevatorBuildGameTests.world(helper, elevator, added));
        StageKeyLedger.get(helper.getLevel().getServer()).remember(team, new StageKeyLedger.Roster(Optional.empty(), Set.of(claim.owner().getUUID())));
        try {
            elevator.grow(null);
        } finally {
            claim.release();
        }

        helper.assertTrue(elevator.level() == 1, "it grows, got level " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    /** A neighbour who claims the ground under the post does not open the rest of their land to it. */
    @GameTest(template = "platform_elevator_grown", batch = "elevator_claim_under")
    public static void aSiteDoesNotGrowIntoTheClaimOfWhoeverClaimedItsPost(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 2);
        ChunkPos post = new ChunkPos(elevator.getBlockPos());
        BlockPos added = ElevatorLayout.upTo(1, ElevatorPhases.LAST).stream().filter(cell -> cell.isPart() && !ElevatorLayout.isCell(0, ElevatorPhases.LAST, cell.local()))
                .map(cell -> SpaceElevatorBuildGameTests.world(helper, elevator, cell.local())).filter(pos -> !new ChunkPos(pos).equals(post)).findFirst().orElseThrow();
        Claim under = Claim.of(helper, "post_neighbour", elevator.getBlockPos()), beside = Claim.of(helper, under.owner(), added);
        try {
            elevator.grow(null);
        } finally {
            under.release();
            beside.release();
        }

        helper.assertTrue(elevator.level() == 0, "the site stays out of the claim, got level " + elevator.level());
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = "platform_elevator_grown", batch = "elevator_claim_repair", timeoutTicks = 100)
    public static void aLoadedSitePutsNothingBackIntoAnotherTeamsClaim(GameTestHelper helper) {
        long team = GameTestIds.next();
        SpaceElevatorBlockEntity elevator = RocketElevatorGameTests.grownSite(helper, SpaceElevatorBuildGameTests.builder(helper, team), team, 1);
        BlockPos ours = ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(ElevatorLayout.Cell::isPart)
                .map(cell -> SpaceElevatorBuildGameTests.world(helper, elevator, cell.local())).filter(pos -> new ChunkPos(pos).equals(new ChunkPos(elevator.getBlockPos())))
                .filter(pos -> !pos.equals(elevator.getBlockPos().above())).findFirst().orElseThrow();
        BlockPos missing = SpaceElevatorBuildGameTests.world(helper, elevator, farthest());
        helper.getLevel().setBlockAndUpdate(missing, Blocks.AIR.defaultBlockState());
        Claim claim = Claim.of(helper, "repair_neighbour", missing);

        elevator.onLoad();

        helper.runAfterDelay(30, () -> {
            boolean isEmpty = helper.getLevel().getBlockState(missing).isAir(), isOursBack = !helper.getLevel().getBlockState(ours).isAir();
            claim.release();
            SpaceElevatorBuildGameTests.forget(helper, elevator);
            helper.assertTrue(isEmpty && isOursBack, "the claim stays as it is, the rest is repaired: " + isEmpty + ", " + isOursBack);
            helper.succeed();
        });
    }

    @GameTest(template = "platform_elevator", batch = "elevator_claim_build")
    public static void aBuildStepStaysOutOfAnotherTeamsClaimAndCostsNothing(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        SpaceElevatorBlockEntity elevator = SpaceElevatorBuildGameTests.placed(helper, player);
        SpaceElevatorBuildGameTests.stock(elevator, ElevatorPhases.FOUNDATION);
        Claim claim = Claim.of(helper, "build_neighbour", SpaceElevatorBuildGameTests.world(helper, elevator, farthest()));
        SpaceElevatorBlockEntity.BuildStatus status;
        try {
            status = elevator.buildNextPhase(player);
        } finally {
            claim.release();
        }

        helper.assertTrue(status == SpaceElevatorBlockEntity.BuildStatus.BLOCKED && elevator.phase() == ElevatorPhases.KIT, "refused, got " + status);
        helper.assertTrue(elevator.stillNeeded().isEmpty(), "the materials are still there");
        SpaceElevatorBuildGameTests.forget(helper, elevator);
        helper.succeed();
    }

    @GameTest(template = "platform_elevator", batch = "elevator_claim_kit")
    public static void aKitIsRefusedWhereItsSiteWouldReachAnotherTeamsClaim(GameTestHelper helper) {
        FakePlayer player = SpaceElevatorBuildGameTests.builder(helper, GameTestIds.next());
        Claim claim = Claim.of(helper, "kit_neighbour",
                ElevatorLayout.toWorld(helper.absolutePos(SpaceElevatorBuildGameTests.CONTROLLER), Direction.NORTH, farthest()));
        try {
            SpaceElevatorBuildGameTests.useKit(helper, player);
        } finally {
            claim.release();
        }

        helper.assertTrue(helper.getBlockState(SpaceElevatorBuildGameTests.CONTROLLER).isAir(), "the kit is not placed");
        helper.succeed();
    }

    private static BlockPos farthest() {
        return ElevatorLayout.cells(ElevatorPhases.FOUNDATION).stream().filter(ElevatorLayout.Cell::isPart).map(ElevatorLayout.Cell::local)
                .max(Comparator.comparingInt(BlockPos::getZ)).orElseThrow();
    }

    /**
     * The first block of a chunk, five blocks above ground nobody built on: tests that share the platforms' chunks leave blocks
     * behind. It stays near the origin, because Create rounds track nodes to float and loses half blocks past 8 million.
     */
    static BlockPos border(GameTestHelper helper) {
        ChunkPos chunk = new ChunkPos(LANES.getAndIncrement() * 8, 2000);
        helper.getLevel().getChunkSource().addRegionTicket(BORDER_TICKET, chunk, 3, chunk);
        return new BlockPos(chunk.getMinBlockX(), helper.absolutePos(new BlockPos(2, 4, 2)).getY(), chunk.getMinBlockZ() + 8);
    }

    /** Runs the test once entities, glue among them, are seen on both sides of the border. */
    static GameTestSequence onceLoaded(GameTestHelper helper, BlockPos border, Runnable test) {
        return helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isPositionEntityTicking(border) && helper.getLevel().isPositionEntityTicking(border.west()), "the border is loaded"))
                .thenExecute(test);
    }

    record Claim(FakePlayer owner, Team team, ChunkTeamData data, ChunkDimPos chunk, CommandSourceStack source) {
        static Claim of(GameTestHelper helper, String ownerName) {
            return of(helper, ownerName, helper.absolutePos(MACHINE));
        }

        static Claim of(GameTestHelper helper, String ownerName, BlockPos at) {
            return of(helper, known(helper, ownerName), at);
        }

        static Claim of(GameTestHelper helper, FakePlayer owner, BlockPos at) {
            Team team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(owner.getUUID()).orElseThrow();
            ChunkTeamData data = FTBChunksAPI.api().getManager().getOrCreateData(team);
            ChunkDimPos chunk = new ChunkDimPos(helper.getLevel().dimension(), new ChunkPos(at));
            CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack();
            if (!data.claim(source, chunk, false).isSuccess()) {
                helper.fail("could not claim " + chunk);
            }
            return new Claim(owner, team, data, chunk, source);
        }

        void release() {
            data.unclaim(source, chunk, false);
        }
    }

    /** FTB Teams knows players from their login; fake players never log in. */
    static FakePlayer known(GameTestHelper helper, String name) {
        FakePlayer player = TutorialEngineGameTests.player(helper, name);
        ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(player, player.getUUID(), name);
        return player;
    }

    private static FakePlayer holding(FakePlayer player, ItemStack wrench, BiConsumer<FakePlayer, ItemStack> prepare) {
        prepare.accept(player, wrench);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        player.setShiftKeyDown(true);
        return player;
    }

    private static void sneakUse(GameTestHelper helper, FakePlayer player) {
        BlockPos pos = helper.absolutePos(MACHINE);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static IPayloadContext contextOf(FakePlayer player) {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(), new Class<?>[]{IPayloadContext.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("player")) {
                        return player;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }
}
