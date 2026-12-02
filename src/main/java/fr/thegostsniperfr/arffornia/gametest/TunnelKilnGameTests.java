package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.tunnel.TunnelKilnBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.ControllerBlock;
import fr.thegostsniperfr.arffornia.multiblock.LineShape;
import fr.thegostsniperfr.arffornia.multiblock.LineShape.Problem;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockShapes;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * The Tunnel Kiln (spec 022) through its shipped definition, on a 7x6x30 platform: the entry at (3, 2, 1) faces north,
 * so the tunnel runs south; the entry ring carries the item input (west) and energy (east) ports, the exit ring the
 * item output (west). A test recipe fires raw iron into an iron ingot.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class TunnelKilnGameTests {
    private static final String PLATFORM = "platform_tunnel";
    private static final AtomicInteger IDS = new AtomicInteger(80_000);
    private static final BlockPos ENTRY = new BlockPos(3, 2, 1);
    private static final int TIME = 120;

    private TunnelKilnGameTests() {
    }

    /** Builds a tunnel of {@code segments} running {@code along} from {@code entry}, placing each block with {@code set}. */
    private static void build(BlockPos entry, Direction along, int segments, BiConsumer<BlockPos, Block> set) {
        set.accept(entry, ModBlocks.TUNNEL_KILN_ENTRY.get());
        Direction side = along.getClockWise();
        for (int step = 0; step <= segments + 1; step++) {
            BlockPos centre = entry.relative(along, step);
            if (step > 0 && step <= segments) {
                set.accept(centre, Blocks.AIR);
            }
            for (int up = -1; up <= 1; up++) {
                for (int across = -1; across <= 1; across++) {
                    if (up != 0 || across != 0) {
                        set.accept(centre.relative(side, across).above(up), ModBlocks.TUNNEL_KILN_CASING.get());
                    }
                }
            }
        }
        set.accept(entry.relative(side, -1), ModBlocks.ITEM_INPUT_PORT.get());
        set.accept(entry.relative(side, 1), ModBlocks.ENERGY_INPUT_PORT.get());
        set.accept(entry.relative(along, segments + 1), ModBlocks.TUNNEL_KILN_EXIT.get());
        set.accept(entry.relative(along, segments + 1).relative(side, -1), ModBlocks.ITEM_OUTPUT_PORT.get());
    }

    private static void build(GameTestHelper helper, int segments) {
        build(ENTRY, Direction.SOUTH, segments, helper::setBlock);
        helper.setBlock(ENTRY, ModBlocks.TUNNEL_KILN_ENTRY.get().defaultBlockState().setValue(ControllerBlock.FACING, Direction.NORTH));
    }

    private static FakePlayer player(ServerLevel level, int id) {
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(level.getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "tunnel" + id));
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static TunnelKilnBlockEntity formed(GameTestHelper helper, int segments) {
        build(helper, segments);
        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(ENTRY), player(helper.getLevel(), IDS.getAndIncrement())).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "A " + segments + "-segment tunnel should form, got " + result);
        return (TunnelKilnBlockEntity) helper.getBlockEntity(ENTRY);
    }

    private static LineShape shape(ServerLevel level) {
        return (LineShape) MultiblockDefinitions.forTrigger(level, ModBlocks.TUNNEL_KILN_ENTRY.get()).orElseThrow().shape();
    }

    private static void assertProblem(GameTestHelper helper, Problem.Kind expected) {
        LineShape.Evaluation result = shape(helper.getLevel()).evaluate(helper.getLevel(), helper.absolutePos(ENTRY));
        helper.assertTrue(result.formation().isEmpty(), "The tunnel must not form");
        helper.assertTrue(result.problem().map(Problem::kind).equals(Optional.of(expected)), "Expected " + expected + ", got " + result.problem());
    }

    /** Raw iron fired into an iron ingot in {@link #TIME} ticks; one shared id, so no suite's recipe collides with it. */
    private static void registerRecipe(ServerLevel level) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/tunnel_iron");
        MachineRecipe recipe = new MachineRecipe(MachineTypes.TUNNEL_KILN.id(), Optional.empty(),
                List.of(SizedIngredient.of(Items.RAW_IRON, 1)), List.of(new ItemStack(Items.IRON_INGOT)), 240, TIME);
        RecipeManager manager = level.getServer().getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(id));
        recipes.add(new RecipeHolder<>(id, recipe));
        manager.replaceRecipes(recipes);
    }

    private static void feed(TunnelKilnBlockEntity kiln, int rawIron) {
        IItemHandler input = kiln.itemView(SideMode.INPUT);
        input.insertItem(0, new ItemStack(Items.RAW_IRON, rawIron), false);
        IEnergyStorage energy = kiln.energyView(SideMode.INPUT);
        while (energy.receiveEnergy(Integer.MAX_VALUE, false) > 0) {
            // fill the buffer
        }
    }

    private static int ingots(TunnelKilnBlockEntity kiln) {
        return kiln.items().getStackInSlot(MachineTypes.TUNNEL_KILN.layout().outputSlot(0)).getCount();
    }

    @GameTest(template = PLATFORM)
    public static void shortestTunnelFormsAndCountsItsSegments(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = formed(helper, 3);

        helper.assertTrue(kiln.segments() == 3 && kiln.parts().size() == 5 * 8 + 1, "3 segments, 41 parts expected, got "
                + kiln.segments() + " segments and " + kiln.parts().size() + " parts");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tunnelAtTheCapForms(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = formed(helper, TunnelKilnBlockEntity.MAX_SEGMENTS);

        helper.assertTrue(kiln.segments() == 24, "24 segments expected, got " + kiln.segments());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tunnelPastTheCapIsRefused(GameTestHelper helper) {
        build(helper, TunnelKilnBlockEntity.MAX_SEGMENTS + 1);

        assertProblem(helper, Problem.Kind.TOO_LONG);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tunnelBelowTheMinimumIsRefused(GameTestHelper helper) {
        build(helper, 2);

        assertProblem(helper, Problem.Kind.TOO_SHORT);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tunnelWithoutAnExitIsRefused(GameTestHelper helper) {
        build(helper, 4);
        helper.setBlock(ENTRY.south(5), ModBlocks.TUNNEL_KILN_CASING.get());

        assertProblem(helper, Problem.Kind.NO_EXIT);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void blockedTunnelIsRefusedAndShownInTheHologram(GameTestHelper helper) {
        build(helper, 4);
        BlockPos blocked = ENTRY.south(2);
        helper.setBlock(blocked, Blocks.STONE);

        assertProblem(helper, Problem.Kind.INCOMPLETE);
        helper.assertTrue(shape(helper.getLevel()).missing(helper.getLevel(), helper.absolutePos(ENTRY), Direction.NORTH).stream()
                .anyMatch(placement -> placement.pos().equals(helper.absolutePos(blocked)) && placement.state().isAir()), "The stone should be shown to clear");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void glassWindowsInSegmentsAreAccepted(GameTestHelper helper) {
        build(helper, 4);
        for (int step = 1; step <= 4; step++) {
            helper.setBlock(ENTRY.south(step).above(), Blocks.GLASS);
        }

        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(ENTRY), player(helper.getLevel(), IDS.getAndIncrement())).orElseThrow();

        helper.assertTrue(result == Multiblocks.Result.FORMED, "Windows over the tunnel should be fine, got " + result);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tunnelWithoutItsOutputPortIsRefused(GameTestHelper helper) {
        build(helper, 3);
        helper.setBlock(ENTRY.south(4).east(), ModBlocks.TUNNEL_KILN_CASING.get());

        assertProblem(helper, Problem.Kind.PORT_COUNT);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void definitionAboveTheCodeCapIsRejected(GameTestHelper helper) {
        LineShape shipped = shape(helper.getLevel());
        LineShape raised = new LineShape(shipped.casing(), shipped.windows(), shipped.exit(), new fr.thegostsniperfr.arffornia.multiblock.CuboidShape.Range(3, 25),
                shipped.entryPorts(), shipped.exitPorts());

        boolean rejected;
        try {
            ModBlocks.TUNNEL_KILN.get().checkShape(raised);
            rejected = false;
        } catch (IllegalArgumentException e) {
            rejected = true;
        }

        helper.assertTrue(rejected, "A data file may not raise the tunnel past 24 segments");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void shippedDefinitionSurvivesTheClientPacket(GameTestHelper helper) {
        LineShape shipped = shape(helper.getLevel());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);

        ModBlocks.TUNNEL_KILN.get().checkShape(shipped);
        MultiblockShapes.STREAM_CODEC.encode(buf, shipped);
        MultiblockShape decoded = MultiblockShapes.STREAM_CODEC.decode(buf);

        helper.assertTrue(decoded.equals(shipped), "The line rules should reach the client unchanged, got " + decoded);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = TIME + 100)
    public static void anItemSpendsTheRecipeTimeInsideWhateverTheLength(GameTestHelper helper) {
        registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = formed(helper, 12);
        feed(kiln, 1);

        helper.runAfterDelay(TIME - 10, () -> helper.assertTrue(ingots(kiln) == 0, "Out too early"));
        helper.runAfterDelay(TIME + 10, () -> {
            helper.assertTrue(ingots(kiln) == 1, "One ingot after the recipe time, got " + ingots(kiln));
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void longTunnelFiresTwelveLotsInTheTimeAShortOneFiresFour(GameTestHelper helper) {
        registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = formed(helper, 12);
        feed(kiln, 12);

        helper.runAfterDelay(TIME + 11 * TunnelKilnBlockEntity.spacing(TIME, 12) + 10, () -> {
            helper.assertTrue(ingots(kiln) == 12, "12 segments: 12 ingots in " + (TIME + 120) + " ticks, got " + ingots(kiln));
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void shortTunnelHoldsThreeLotsAtOnce(GameTestHelper helper) {
        registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = formed(helper, 3);
        feed(kiln, 12);

        helper.runAfterDelay(TIME + 2 * TunnelKilnBlockEntity.spacing(TIME, 3) + 20, () -> {
            helper.assertTrue(ingots(kiln) == 3, "3 segments, one lot every 40 ticks: 3 ingots by tick 220, got " + ingots(kiln));
            helper.assertTrue(kiln.lots().size() <= 3, "Never more lots than segments, got " + kiln.lots().size());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void throughputFlattensAtTheCap(GameTestHelper helper) {
        int capped = TunnelKilnBlockEntity.spacing(TIME, TunnelKilnBlockEntity.MAX_SEGMENTS);

        helper.assertTrue(TunnelKilnBlockEntity.spacing(TIME, 3) == 40 && capped == 5 && TunnelKilnBlockEntity.spacing(TIME, 64) < capped,
                "Spacing should shrink with length; the cap is what stops it");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void withoutEnergyNothingMoves(GameTestHelper helper) {
        registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = formed(helper, 3);
        kiln.itemView(SideMode.INPUT).insertItem(0, new ItemStack(Items.RAW_IRON, 2), false);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(kiln.lots().stream().allMatch(lot -> lot.age() == 0), "Lots must not move without power");
            helper.assertTrue(kiln.status() == MachineStatus.NO_ENERGY, "Expected no energy, got " + kiln.status());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void breakingTheTunnelDropsTheItemsRidingIt(GameTestHelper helper) {
        registerRecipe(helper.getLevel());
        TunnelKilnBlockEntity kiln = formed(helper, 12);
        feed(kiln, 3);

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(kiln.lots().size() == 3, "Three lots should be riding, got " + kiln.lots().size());
            helper.destroyBlock(ENTRY.south(6).above());
            int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(ENTRY)).inflate(3)).stream()
                    .filter(item -> item.getItem().is(Items.RAW_IRON)).mapToInt(item -> item.getItem().getCount()).sum();
            helper.assertTrue(dropped == 3, "The three riding raw iron should drop, got " + dropped);
            helper.assertBlockPresent(ModBlocks.TUNNEL_KILN_ENTRY.get(), ENTRY);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void ridingLotsSurviveSavingAndLoading(GameTestHelper helper) {
        TunnelKilnBlockEntity kiln = formed(helper, 3);
        registerRecipe(helper.getLevel());
        feed(kiln, 1);
        kiln.serverTick(helper.getLevel());
        kiln.serverTick(helper.getLevel());
        var saved = kiln.saveWithoutMetadata(helper.getLevel().registryAccess());

        TunnelKilnBlockEntity loaded = new TunnelKilnBlockEntity(kiln.getBlockPos(), kiln.getBlockState());
        loaded.loadWithComponents(saved, helper.getLevel().registryAccess());

        helper.assertTrue(loaded.lots().size() == 1 && loaded.lots().getFirst().input().is(Items.RAW_IRON) && loaded.lots().getFirst().age() >= 1,
                "The riding lot should load with its age, got " + loaded.lots().size() + " lots");
        helper.succeed();
    }

    /** Holds test chunks at a chosen level, like a player's view distance would. */
    private static final TicketType<ChunkPos> TEST_TICKET = TicketType.create("arffornia_tunnel_test", Comparator.comparingLong(ChunkPos::toLong));

    /** Keeps {@code chunk} block-ticking, its neighbours loaded but not ticking. */
    private static void hold(ServerLevel level, ChunkPos chunk, boolean held) {
        if (held) {
            level.getChunkSource().addRegionTicket(TEST_TICKET, chunk, 1, chunk);
        } else {
            level.getChunkSource().removeRegionTicket(TEST_TICKET, chunk, 1, chunk);
        }
    }

    /**
     * A 12-segment tunnel built across a chunk border far from the test grid, both chunks held ticking. Releasing the
     * exit's chunk leaves it loaded at the edge, where blocks do not tick: the kiln pauses with its lot where it was,
     * then resumes and delivers once the chunk ticks again.
     */
    @GameTest(template = PLATFORM, timeoutTicks = 1200)
    public static void kilnPausesWhileItsExitChunkDoesNotTickAndResumes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos entry = new BlockPos(16 * 4000 + 8, helper.absolutePos(ENTRY).getY(), 16 * 4000 + 8);
        ChunkPos entryChunk = new ChunkPos(entry);
        ChunkPos exitChunk = new ChunkPos(entry.east(13));
        hold(level, entryChunk, true);
        hold(level, exitChunk, true);
        build(entry, Direction.EAST, 12, (pos, block) -> level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL));
        level.setBlock(entry, ModBlocks.TUNNEL_KILN_ENTRY.get().defaultBlockState().setValue(ControllerBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        registerRecipe(level);
        Multiblocks.Result result = Multiblocks.tryForm(level, entry, player(level, IDS.getAndIncrement())).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The tunnel across the border should form, got " + result);
        TunnelKilnBlockEntity kiln = (TunnelKilnBlockEntity) level.getBlockEntity(entry);
        feed(kiln, 1);
        int[] frozenAge = new int[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(kiln.lots().size() == 1 && kiln.lots().getFirst().age() > 10, "Waiting for the lot to ride"))
                .thenExecute(() -> hold(level, exitChunk, false))
                .thenWaitUntil(() -> helper.assertTrue(!level.shouldTickBlocksAt(exitChunk.toLong()) && kiln.status() == MachineStatus.PAUSED,
                        "Waiting for the exit chunk to stop ticking and the kiln to pause, status " + kiln.status()))
                .thenExecute(() -> frozenAge[0] = kiln.lots().getFirst().age())
                .thenIdle(TIME)
                .thenExecute(() -> {
                    helper.assertTrue(kiln.lots().size() == 1 && kiln.lots().getFirst().age() == frozenAge[0] && ingots(kiln) == 0,
                            "A paused kiln must keep its lot where it was");
                    hold(level, exitChunk, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(ingots(kiln) == 1 && kiln.lots().isEmpty(), "The kiln should resume and deliver once the chunk ticks"))
                .thenExecute(() -> {
                    hold(level, entryChunk, false);
                    hold(level, exitChunk, false);
                })
                .thenSucceed();
    }
}
