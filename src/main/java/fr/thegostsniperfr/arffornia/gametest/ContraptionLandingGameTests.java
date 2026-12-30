package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.mounted.CartAssemblerBlockEntity;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.gametest.WrenchClaimGameTests.Claim;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

/** Trains and carts land by the claim of the machine that takes them apart, and never lose what their chests hold. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ContraptionLandingGameTests {
    private static final int DIAMONDS = 17;

    private ContraptionLandingGameTests() {
    }

    @GameTest(template = "platform", batch = "cart_lands_at_home")
    public static void aCartBuiltOutsideLandsWithItsChestOnItsOwnersLand(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        Claim claim = Claim.of(helper, "cart_home", border);
        try {
            BlockPos home = border.east(3);
            Minecart cart = cartWithChest(helper, border.west(4), BlockPos.ZERO);
            takeApart(helper, cart, home);
            helper.assertTrue(cart.getPassengers().isEmpty(), "the assembler took the cart apart");
            assertFilledChest(helper, home.above());
        } finally {
            claim.release();
        }
        helper.succeed();
    }

    @GameTest(template = "platform", batch = "cart_stays_whole")
    public static void aCartStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        Claim claim = Claim.of(helper, "cart_neighbour", border);
        try {
            Minecart cart = cartWithChest(helper, border.west(5), new BlockPos(1, 0, 0));
            takeApart(helper, cart, border.west());
            helper.assertTrue(cart.getFirstPassenger() instanceof OrientedContraptionEntity, "the contraption stays on its cart");
            helper.assertTrue(helper.getLevel().getBlockState(border.above()).isAir(), "nothing lands in the claim");
            cart.discard();
        } finally {
            claim.release();
        }
        helper.succeed();
    }

    @GameTest(template = "platform", batch = "train_lands_at_station", timeoutTicks = 200)
    public static void aTrainAcrossTheBorderOfItsStationsClaimLandsWithItsChest(GameTestHelper helper) {
        BlockPos border = railway(helper);
        Claim claim = Claim.of(helper, "station_home", border);
        BlockPos chest = border.above(2);
        rideAndLand(helper, claim, border, Direction.WEST, border.south(2), chest, true, station -> { });
    }

    @GameTest(template = "platform", batch = "train_other_claim", timeoutTicks = 200)
    public static void aStationDoesNotBuildATrainFromBlocksInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = railway(helper);
        Claim claim = Claim.of(helper, "station_next", border);
        BlockPos chest = border.offset(1, 2, 0);
        rideAndLand(helper, claim, border.west(), Direction.EAST, border.offset(-2, 0, 2), chest, false, station -> { });
    }

    @GameTest(template = "platform", batch = "train_stays_whole", timeoutTicks = 200)
    public static void aTrainStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = railway(helper);
        Claim claim = Claim.of(helper, "train_neighbour", border);
        claim.release();
        BlockPos chest = border.offset(1, 2, 0);
        rideAndLand(helper, claim, border.west(), Direction.EAST, border.offset(-2, 0, 2), chest, true, station -> {
            Claim landing = Claim.of(helper, "train_neighbour", border);
            helper.assertFalse(station.tryDisassembleTrain(null), "the station leaves the train whole");
            helper.assertTrue(helper.getLevel().getBlockState(chest).isAir(), "nothing lands in the claim");
            landing.release();
        });
    }

    /** Create rounds track nodes to float: past 8 million blocks, where a GameTest may stand, half blocks are lost and no train is built. */
    private static BlockPos railway(GameTestHelper helper) {
        BlockPos platform = helper.absolutePos(new BlockPos(2, 4, 2));
        return WrenchClaimGameTests.border(helper, new BlockPos(platform.getX() % 100_000, platform.getY(), platform.getZ() % 100_000));
    }

    private static void rideAndLand(GameTestHelper helper, Claim claim, BlockPos stationTrack, Direction ahead, BlockPos stationPos, BlockPos chest, boolean rides,
                                    Consumer<StationBlockEntity> whileParked) {
        ServerLevel level = helper.getLevel();
        for (int along = -3; along <= 8; along++) {
            BlockPos rail = stationTrack.relative(ahead, along);
            level.setBlockAndUpdate(rail.below(), Blocks.STONE.defaultBlockState());
            put(level, rail, "create:track[shape=xo]");
        }
        level.setBlockAndUpdate(stationPos.below(), Blocks.STONE.defaultBlockState());
        put(level, stationPos, "create:track_station");
        StationBlockEntity station = (StationBlockEntity) level.getBlockEntity(stationPos);
        CompoundTag target = new CompoundTag();
        target.put("TargetTrack", NbtUtils.writeBlockPos(stationTrack.subtract(stationPos)));
        target.putBoolean("TargetDirection", ahead == Direction.EAST);
        station.loadWithComponents(target, level.registryAccess());

        BlockPos bogey = stationTrack.relative(ahead).above();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(station.getStation() != null, "the station finds its track"))
                .thenExecute(() -> {
                    helper.assertTrue(station.enterAssemblyMode(null), "the station builds trains");
                    helper.assertTrue(station.getAssemblyDirection() == ahead, "towards " + ahead + ", got " + station.getAssemblyDirection());
                    put(level, bogey, "create:small_bogey[axis=x]");
                    put(level, bogey.above(), "create:railway_casing");
                    put(level, bogey.above(2), "create:controls[facing=west]");
                    put(level, bogey.above().south(), "create:railway_casing");
                    put(level, bogey.above(2).south(), "create:controls[facing=east]");
                    fillChest(level, chest);
                    level.addFreshEntity(new SuperGlueEntity(level, AABB.encapsulatingFullBlocks(bogey, chest).minmax(new AABB(bogey.above(2).south()))));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    station.assemble(UUID.randomUUID());
                    helper.assertTrue(level.getBlockState(bogey).isAir() == rides && level.getBlockState(chest).isAir() == rides,
                            "the station " + (rides ? "builds" : "refuses") + " the train, got " + problem(station));
                    station.exitAssemblyMode();
                })
                .thenIdle(30)
                .thenExecute(() -> whileParked.accept(station))
                .thenExecute(() -> {
                    station.enterAssemblyMode(null);
                    claim.release();
                    assertFilledChest(helper, chest);
                })
                .thenSucceed();
    }

    private static Minecart cartWithChest(GameTestHelper helper, BlockPos assembler, BlockPos chestOffset) {
        ServerLevel level = helper.getLevel();
        assembler(level, assembler, true);
        level.setBlockAndUpdate(assembler.above(), Blocks.STONE.defaultBlockState());
        BlockPos chest = assembler.above().offset(chestOffset);
        fillChest(level, chest);
        level.addFreshEntity(new SuperGlueEntity(level, AABB.encapsulatingFullBlocks(assembler.above(), chest)));
        Minecart cart = EntityType.MINECART.create(level);
        cart.setPos(assembler.getBottomCenter());
        level.addFreshEntity(cart);
        ((CartAssemblerBlockEntity) level.getBlockEntity(assembler)).tryAssemble(cart);
        helper.assertTrue(cart.getFirstPassenger() instanceof OrientedContraptionEntity && level.getBlockState(chest).isAir(),
                "the chest rides the cart, got " + problem(level.getBlockEntity(assembler)));
        return cart;
    }

    private static void takeApart(GameTestHelper helper, Minecart cart, BlockPos assembler) {
        ServerLevel level = helper.getLevel();
        assembler(level, assembler, false);
        cart.setPos(assembler.getBottomCenter());
        cart.positionRider(cart.getFirstPassenger());
        ((CartAssemblerBlockEntity) level.getBlockEntity(assembler)).tryAssemble(cart);
    }

    private static void assembler(ServerLevel level, BlockPos pos, boolean powered) {
        level.setBlockAndUpdate(pos.below(), (powered ? Blocks.REDSTONE_BLOCK : Blocks.STONE).defaultBlockState());
        level.setBlock(pos, state("create:cart_assembler[rail_type=regular,shape=east_west,powered=" + powered + "]"), 2);
    }

    private static void fillChest(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ((Container) level.getBlockEntity(pos)).setItem(4, new ItemStack(Items.DIAMOND, DIAMONDS));
    }

    private static void assertFilledChest(GameTestHelper helper, BlockPos pos) {
        helper.assertTrue(helper.getLevel().getBlockEntity(pos) instanceof Container chest && chest.getItem(4).is(Items.DIAMOND) && chest.getItem(4).getCount() == DIAMONDS,
                "the chest stands with its contents, got " + helper.getLevel().getBlockState(pos));
    }

    private static String problem(BlockEntity machine) {
        return machine.saveWithoutMetadata(machine.getLevel().registryAccess()).getCompound("LastException").toString();
    }

    private static void put(ServerLevel level, BlockPos pos, String state) {
        level.setBlockAndUpdate(pos, state(state));
    }

    private static BlockState state(String state) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(state, e);
        }
    }
}
