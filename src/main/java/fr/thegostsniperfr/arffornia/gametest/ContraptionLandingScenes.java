package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.mounted.CartAssemblerBlockEntity;
import com.simibubi.create.content.contraptions.piston.PistonContraption;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.logistics.packagePort.PackagePortBlockEntity;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import fr.thegostsniperfr.arffornia.gametest.WrenchClaimGameTests.Claim;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** What {@link ContraptionLandingGameTests} plays. Apart, because runs without Create read every test class. */
final class ContraptionLandingScenes {
    private static final int DIAMONDS = 17;

    private ContraptionLandingScenes() {
    }

    static void aCartBuiltOutsideLandsWithItsChestOnItsOwnersLand(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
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
        }).thenSucceed();
    }

    static void aCartStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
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
        }).thenSucceed();
    }

    static void aCartTakenApartInAnotherTeamsClaimDropsWhatItsBlocksHold(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
            Claim claim = Claim.of(helper, "cart_visitor", border);
            ServerLevel level = helper.getLevel();
            try {
                for (String holder : List.of("minecraft:chest", "create:brown_toolbox", "create:basin", "create:millstone", "create:mechanical_crafter", "create:item_drain",
                        "create:chute", "create:mechanical_saw", "create:deployer", "create:mechanical_arm", "create:stock_ticker", "create:white_postbox",
                        "create:andesite_tunnel")) {
                    AtomicInteger held = new AtomicInteger();
                    Minecart cart = cartWith(helper, border.west(4), BlockPos.ZERO, pos -> {
                        put(level, pos, holder);
                        held.set(fillWithWheat(level, pos));
                    });
                    AbstractContraptionEntity contraption = (AbstractContraptionEntity) cart.getFirstPassenger();
                    BlockPos visited = border.east(3);
                    cart.setPos(visited.getBottomCenter());
                    cart.positionRider(contraption);

                    contraption.disassemble();

                    AABB around = new AABB(visited).inflate(3);
                    int dropped = level.getEntitiesOfClass(ItemEntity.class, around, item -> item.getItem().is(Items.WHEAT)).stream().mapToInt(item -> item.getItem().getCount()).sum();
                    helper.assertTrue(level.getBlockState(visited.above()).isAir(), holder + " does not land in the claim");
                    helper.assertTrue(held.get() > 0 != holder.endsWith("tunnel") && dropped == held.get(), holder + " held " + held + " wheat and dropped " + dropped);
                    level.getEntitiesOfClass(ItemEntity.class, around).forEach(ItemEntity::discard);
                    cart.discard();
                }
            } finally {
                claim.release();
            }
        }).thenSucceed();
    }

    static void aTrainAcrossTheBorderOfItsStationsClaimLandsWithItsChest(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        Claim claim = Claim.of(helper, "station_home", border);
        BlockPos chest = border.above(2);
        rideAndLand(helper, claim, border, Direction.WEST, border.south(2), chest, true, station -> { });
    }

    static void aStationDoesNotBuildATrainFromBlocksInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        Claim claim = Claim.of(helper, "station_next", border);
        BlockPos chest = border.offset(1, 2, 0);
        rideAndLand(helper, claim, border.west(), Direction.EAST, border.offset(-2, 0, 2), chest, false, station -> { });
    }

    static void aTrainStaysWholeWhereItsChestWouldLandInAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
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

    static void aPistonDoesNotTakeItsPolesFromAnotherTeamsClaim(GameTestHelper helper) {
        BlockPos border = WrenchClaimGameTests.border(helper);
        WrenchClaimGameTests.onceLoaded(helper, border, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos piston = border.west();
            put(level, border.east(), "create:piston_extension_pole[facing=west]");
            put(level, border, "create:piston_extension_pole[facing=west]");
            put(level, piston, "create:mechanical_piston[facing=west]");
            put(level, piston.west(), "minecraft:stone");

            boolean onFreeLand = builds(level, piston);
            Claim claim = Claim.of(helper, "piston_visitor", border);
            boolean fromTheClaim = builds(level, piston);
            claim.release();

            helper.assertTrue(onFreeLand, "a piston on free land takes its poles");
            helper.assertFalse(fromTheClaim, "a piston leaves the poles of the claim");
        }).thenSucceed();
    }

    private static boolean builds(ServerLevel level, BlockPos piston) {
        try {
            PistonContraption contraption = new PistonContraption(Direction.WEST, false);
            return contraption.assemble(level, piston);
        } catch (AssemblyException refused) {
            return false;
        }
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
                .thenWaitUntil(() -> helper.assertTrue(station.getStation() != null && level.isPositionEntityTicking(bogey) && level.isPositionEntityTicking(chest),
                        "the station finds its track, and the glue will be seen in both chunks"))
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
                            "the station " + (rides ? "builds" : "refuses") + " the train, got " + problem(station) + ", bogey " + level.getBlockState(bogey) + ", chest " + level.getBlockState(chest));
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
        return cartWith(helper, assembler, chestOffset, pos -> fillChest(helper.getLevel(), pos));
    }

    private static Minecart cartWith(GameTestHelper helper, BlockPos assembler, BlockPos offset, Consumer<BlockPos> holder) {
        ServerLevel level = helper.getLevel();
        assembler(level, assembler, true);
        level.setBlockAndUpdate(assembler.above(), Blocks.STONE.defaultBlockState());
        BlockPos held = assembler.above().offset(offset);
        holder.accept(held);
        level.addFreshEntity(new SuperGlueEntity(level, AABB.encapsulatingFullBlocks(assembler.above(), held)));
        Minecart cart = EntityType.MINECART.create(level);
        cart.setPos(assembler.getBottomCenter());
        level.addFreshEntity(cart);
        ((CartAssemblerBlockEntity) level.getBlockEntity(assembler)).tryAssemble(cart);
        helper.assertTrue(cart.getFirstPassenger() instanceof OrientedContraptionEntity && level.getBlockState(held).isAir(),
                "the block rides the cart, got " + problem(level.getBlockEntity(assembler)));
        level.removeBlock(assembler, false);
        return cart;
    }

    /** How much the block took. The deployer and the arm take nothing from outside before their first tick. */
    private static int fillWithWheat(ServerLevel level, BlockPos pos) {
        BlockEntity machine = level.getBlockEntity(pos);
        if (machine instanceof DeployerBlockEntity || machine instanceof ArmBlockEntity) {
            CompoundTag wheat = (CompoundTag) new ItemStack(Items.WHEAT, 5).save(level.registryAccess());
            wheat.putByte("Slot", (byte) 0);
            ListTag inventory = new ListTag();
            inventory.add(wheat);
            CompoundTag data = machine.saveWithoutMetadata(level.registryAccess());
            data.put(machine instanceof ArmBlockEntity ? "HeldItem" : "Inventory", machine instanceof ArmBlockEntity ? wheat : inventory);
            machine.loadWithComponents(data, level.registryAccess());
            return 5;
        }
        if (machine instanceof PackagePortBlockEntity port) {
            port.inventory.setStackInSlot(0, new ItemStack(Items.WHEAT, 5));
            return 5;
        }
        IItemHandler contents = Stream.of((Direction) null, Direction.NORTH).map(side -> level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side)).filter(Objects::nonNull).findFirst().orElse(null);
        int taken = 0;
        for (int stack = 0; contents != null && stack < 2; stack++) {
            taken += 64 - ItemHandlerHelper.insertItem(contents, new ItemStack(Items.WHEAT, 64), false).getCount();
        }
        return taken;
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
