package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.accelerator.BeamLoss;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.RingValidator;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.InjectorBlockEntity.RunState;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonConfig;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipeInput;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static fr.thegostsniperfr.arffornia.gametest.AcceleratorRingGameTests.BEAM_Y;
import static fr.thegostsniperfr.arffornia.gametest.AcceleratorRingGameTests.DETECTOR_LAYERS;
import static fr.thegostsniperfr.arffornia.gametest.AcceleratorRingGameTests.INJECTOR;
import static fr.thegostsniperfr.arffornia.gametest.AcceleratorRingGameTests.PLATFORM;

/**
 * The Particle Accelerator's run (spec 022, item 7) on the octagon ring of {@link AcceleratorRingGameTests}: two of its
 * pylons set to boosters at level 3 (ceiling about 121), a Spectrometer on its east segment, iron and water in the
 * Injector, and a test recipe that turns one iron ingot and 100 mB of water into a diamond at 100 beam energy.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AcceleratorRunGameTests {
    /** Their own batch: a dozen 72x40 platforms running rings at once slow the server for time-sensitive suites. */
    private static final String BATCH = "accelerator_run";
    private static final ResourceLocation RECIPE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/accelerator_iron");
    private static final int RECIPE_ENERGY = 100;
    private static final BlockPos CORE = new BlockPos(28, BEAM_Y, 12);

    private AcceleratorRunGameTests() {
    }

    private record Rig(FakePlayer player, InjectorBlockEntity injector, List<BlockPos> heads, DetectorBlockEntity detector) {
    }

    private static void registerRecipe(GameTestHelper helper) {
        AcceleratorRecipe recipe = new AcceleratorRecipe(Optional.empty(), List.of(SizedIngredient.of(Items.IRON_INGOT, 1)),
                Optional.of(SizedFluidIngredient.of(Fluids.WATER, 100)), ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "spectrometer"),
                RECIPE_ENERGY, 0, List.of(new ItemStack(Items.DIAMOND)));
        RecipeManager manager = helper.getLevel().getServer().getRecipeManager();
        if (manager.byKey(RECIPE).isPresent()) {
            return;
        }
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.add(new RecipeHolder<>(RECIPE, recipe));
        manager.replaceRecipes(recipes);
    }

    /** A Spectrometer whose core is at {@code core}, its beam hole along z. */
    private static DetectorBlockEntity detector(GameTestHelper helper, BlockPos core, FakePlayer player) {
        for (int y = 0; y < 5; y++) {
            for (int z = 0; z < 5; z++) {
                for (int x = 0; x < 5; x++) {
                    char key = DETECTOR_LAYERS[y][z].charAt(x);
                    if (key != ' ') {
                        helper.setBlock(core.offset(x - 2, y - 2, z - 2), AcceleratorRingGameTests.detectorBlock(key));
                    }
                }
            }
        }
        Multiblocks.Result result = Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(core), player).orElseThrow();
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Spectrometer should form, got " + result);
        return (DetectorBlockEntity) helper.getBlockEntity(core);
    }

    /** The ring, closed and valid, with two level-3 boosters and a Spectrometer, fed with {@code iron} ingots. */
    private static Rig rig(GameTestHelper helper, int iron) {
        registerRecipe(helper);
        FakePlayer player = AcceleratorRingGameTests.player(helper, 8);
        InjectorBlockEntity injector = AcceleratorRingGameTests.injector(helper, player);
        DetectorBlockEntity detector = detector(helper, CORE, player);
        List<BlockPos> heads = AcceleratorRingGameTests.octagon(helper, player);
        for (BlockPos head : List.of(heads.get(0), heads.get(4))) {
            BlockPos pos = helper.absolutePos(head);
            player.moveTo(pos.getX() + 2, pos.getY(), pos.getZ());
            helper.assertTrue(PylonConfig.apply(player, pos, PylonRole.BOOSTER, 3, 1, false) == PylonConfig.Result.APPLIED, "fixture: booster");
        }
        AcceleratorRingGameTests.closeRing(helper, injector, heads);
        helper.assertTrue(injector.ringState().valid() && injector.ringState().detectors().size() == 1,
                "fixture: a valid ring carrying the Spectrometer, got " + injector.ringState());
        feed(injector, iron, InjectorBlockEntity.TANK_CAPACITY);
        return new Rig(player, injector, heads, detector);
    }

    private static void feed(InjectorBlockEntity injector, int iron, int water) {
        if (iron > 0) {
            injector.items().insertItem(0, new ItemStack(Items.IRON_INGOT, iron), false);
        }
        injector.medium().fill(new FluidStack(Fluids.WATER, water), IFluidHandler.FluidAction.EXECUTE);
        while (injector.energy().receiveEnergy(Integer.MAX_VALUE, false) > 0) {
        }
    }

    private static int iron(InjectorBlockEntity injector) {
        return injector.items().getStackInSlot(0).getCount() + injector.items().getStackInSlot(1).getCount();
    }

    private static int diamonds(DetectorBlockEntity detector) {
        return detector.items().getStackInSlot(detector.type().layout().outputSlot(0)).getCount();
    }

    private static int dropped(GameTestHelper helper, BlockPos around, Item item, int radius) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(around)).inflate(radius)).stream()
                .filter(entity -> entity.getItem().is(item)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    // ---- the run ---------------------------------------------------------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 200)
    public static void ringSpinsUpInTheTimeItsBoostersAndLengthGive(GameTestHelper helper) {
        Rig rig = rig(helper, 8);
        InjectorBlockEntity injector = rig.injector();
        int expected = (int) Math.ceil(RECIPE_ENERGY / injector.gainPerTick());
        AtomicLong spinStart = new AtomicLong(-1);
        AtomicLong colliding = new AtomicLong(-1);
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            if (injector.runState() == RunState.SPIN_UP && spinStart.get() < 0) {
                spinStart.set(now);
            }
            if (injector.runState() == RunState.COLLIDING && colliding.get() < 0) {
                colliding.set(now);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(colliding.get() > 0, "still spinning up: " + injector.runStatus().getString());
            long took = colliding.get() - spinStart.get();
            helper.assertTrue(Math.abs(took - expected) <= 1, "Spin-up should take about " + expected + " ticks (E / gain per lap x lap time), took " + took);
            helper.assertTrue(iron(injector) == 8, "Spinning up takes no input");
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 400)
    public static void oneCollisionPerCycleUntilTheInputsRunOutThenTheBeamIsDumpedKeepingHalfItsEnergy(GameTestHelper helper) {
        Rig rig = rig(helper, 3);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong lastEnergy = new AtomicLong();
        AtomicLong firstCollision = new AtomicLong(-1);
        AtomicLong thirdCollision = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (injector.isRunning()) {
                lastEnergy.set(Math.round(injector.beamEnergy()));
            }
            if (injector.collisions() >= 1 && firstCollision.get() < 0) {
                firstCollision.set(helper.getLevel().getGameTime());
            }
            if (injector.collisions() >= 3 && thirdCollision.get() < 0) {
                thirdCollision.set(helper.getLevel().getGameTime());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(injector.runState() == RunState.DUMP || injector.runState() == RunState.READY && injector.keptEnergy() > 0,
                    "The run should stop cleanly when the iron runs out, state " + injector.runState());
            helper.assertTrue(injector.collisions() == 3 && diamonds(rig.detector()) == 3 && iron(injector) == 0,
                    "Three iron make three diamonds, one per collision: " + injector.collisions() + " / " + diamonds(rig.detector()));
            helper.assertTrue(thirdCollision.get() - firstCollision.get() == 2L * InjectorBlockEntity.COLLISION_TICKS,
                    "One collision per detector per cycle of " + InjectorBlockEntity.COLLISION_TICKS + " ticks");
            helper.assertTrue(injector.medium().getFluidAmount() == InjectorBlockEntity.TANK_CAPACITY - 300, "100 mB of water per collision");
            helper.assertTrue(Math.abs(injector.keptEnergy() - lastEnergy.get() / 2.0) <= 1, "The dump keeps half the beam energy: "
                    + injector.keptEnergy() + " of " + lastEnergy.get());
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 400)
    public static void nextRunStartsFromTheEnergyTheDumpKept(GameTestHelper helper) {
        Rig rig = rig(helper, 1);
        InjectorBlockEntity injector = rig.injector();
        AtomicBoolean refed = new AtomicBoolean();
        AtomicLong kept = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (!refed.get() && injector.runState() == RunState.READY && injector.keptEnergy() > 0) {
                kept.set(Math.round(injector.keptEnergy()));
                refed.set(true);
                feed(injector, 1, 0);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(refed.get() && injector.runState() == RunState.SPIN_UP || injector.runState() == RunState.COLLIDING,
                    "waiting for the second run, state " + injector.runState());
            helper.assertTrue(injector.keptEnergy() == 0 && injector.beamEnergy() >= kept.get(), "The second run starts from the kept energy "
                    + kept.get() + ", has " + injector.beamEnergy());
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 200)
    public static void redstoneSignalStopsTheRunCleanly(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        AtomicBoolean powered = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (!powered.get() && injector.runState() == RunState.COLLIDING) {
                powered.set(true);
                helper.setBlock(INJECTOR.north(), Blocks.REDSTONE_BLOCK);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(powered.get() && injector.runState() == RunState.DUMP, "A redstone signal dumps the beam, state " + injector.runState());
            helper.assertTrue(injector.lastLoss() == null, "A clean stop is no beam loss");
        });
    }

    // ---- beam loss -------------------------------------------------------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void brokenPylonMidRunLosesTheBeamBreaksNoBlockAndKeepsTheInputs(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        BlockPos first = new BlockPos(20, BEAM_Y, 20);
        BlockPos second = new BlockPos(19, BEAM_Y, 20);
        AtomicLong ironBefore = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (ironBefore.get() < 0 && injector.runState() == RunState.COLLIDING && injector.collisions() >= 1) {
                ironBefore.set(iron(injector));
                helper.setBlock(first, Blocks.COBBLESTONE);
                helper.setBlock(second, Blocks.COBBLESTONE);
                helper.getLevel().destroyBlock(helper.absolutePos(rig.heads().get(4)), false);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(injector.runState() == RunState.BEAM_LOSS, "Breaking a pylon mid-run loses the beam, state " + injector.runState());
            helper.assertTrue(injector.lastLoss() != null && injector.lastLoss().end() == BeamLoss.End.STOPPED
                    && injector.lastLoss().at().equals(helper.absolutePos(first)), "It stops at the first block on its way: " + injector.lastLoss());
            helper.assertBlockPresent(Blocks.COBBLESTONE, first);
            helper.assertBlockPresent(Blocks.COBBLESTONE, second);
            helper.assertTrue(iron(injector) == ironBefore.get(), "The inputs are kept: only collisions take them");
            helper.assertTrue(injector.beamEnergy() == 0 && injector.keptEnergy() == 0, "The beam's energy is lost");
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void powerLossLosesTheBeamAtTheInjector(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        AtomicBoolean drained = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (!drained.get() && injector.runState() == RunState.COLLIDING) {
                drained.set(true);
                injector.energy().setEnergy(0);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(injector.runState() == RunState.BEAM_LOSS, "No power loses the beam, state " + injector.runState());
            helper.assertTrue(injector.lastLoss() != null && injector.lastLoss().end() == BeamLoss.End.STOPPED,
                    "Leaving the Injector toward its first pylon, the beam stops on the Injector's own casing or pylon: " + injector.lastLoss());
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamTravelsEightBlocksAndBreaksNothingPastThem(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, BEAM_Y, 30);
        helper.setBlock(new BlockPos(11, BEAM_Y, 30), Blocks.STONE);

        BeamLoss.Outcome outcome = BeamLoss.fire(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(from.east(20)), 8);

        helper.assertTrue(outcome.end() == BeamLoss.End.DISSIPATED && outcome.cells() == 8, "Nothing within 8 blocks: sparks, got " + outcome);
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(11, BEAM_Y, 30));
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamRangeIsCappedAtSixteenBlocks(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, BEAM_Y, 30);
        helper.setBlock(new BlockPos(19, BEAM_Y, 30), Blocks.STONE);

        BeamLoss.Outcome outcome = BeamLoss.fire(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(from.east(40)), 40);

        helper.assertTrue(outcome.end() == BeamLoss.End.DISSIPATED && outcome.cells() == BeamLoss.CODE_CAP, "The code caps the range at 16: " + outcome);
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(19, BEAM_Y, 30));
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamStopsAtUnbreakableBlocksAndAcceleratorParts(GameTestHelper helper) {
        FakePlayer player = AcceleratorRingGameTests.player(helper, 8);
        helper.setBlock(new BlockPos(5, BEAM_Y, 30), Blocks.BEDROCK);
        helper.setBlock(new BlockPos(8, BEAM_Y, 30), Blocks.STONE);
        BlockPos pylon = AcceleratorRingGameTests.pylon(helper, ModBlocks.PYLON_MK1.get(), 5, 34, player);

        BeamLoss.Outcome bedrock = BeamLoss.fire(helper.getLevel(), helper.absolutePos(new BlockPos(2, BEAM_Y, 30)),
                helper.absolutePos(new BlockPos(12, BEAM_Y, 30)), 8);
        BeamLoss.Outcome part = BeamLoss.fire(helper.getLevel(), helper.absolutePos(new BlockPos(2, BEAM_Y, 34)),
                helper.absolutePos(new BlockPos(12, BEAM_Y, 34)), 8);

        helper.assertTrue(bedrock.end() == BeamLoss.End.STOPPED, "Bedrock stops the beam: " + bedrock);
        helper.assertBlockPresent(Blocks.BEDROCK, new BlockPos(5, BEAM_Y, 30));
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(8, BEAM_Y, 30));
        helper.assertTrue(part.end() == BeamLoss.End.STOPPED, "A pylon stops the beam unharmed: " + part);
        helper.assertBlockPresent(ModBlocks.PYLON_MK1.get(), pylon);
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamLeavesEveryBlockItHitsWhole(GameTestHelper helper) {
        List<Block> hit = List.of(Blocks.STONE, Blocks.GLASS, Blocks.TNT, Blocks.CHEST, Blocks.OAK_LEAVES);
        List<BeamLoss.Outcome> outcomes = new ArrayList<>();
        for (int row = 0; row < hit.size(); row++) {
            helper.setBlock(new BlockPos(6, BEAM_Y, 28 + 2 * row), hit.get(row));
            BlockPos from = new BlockPos(2, BEAM_Y, 28 + 2 * row);

            outcomes.add(BeamLoss.fire(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(from.east(10)), 8));
        }

        for (int row = 0; row < hit.size(); row++) {
            helper.assertBlockPresent(hit.get(row), new BlockPos(6, BEAM_Y, 28 + 2 * row));
        }
        helper.assertTrue(outcomes.stream().allMatch(outcome -> outcome.end() == BeamLoss.End.STOPPED && outcome.cells() == 4), "Each stops the beam: " + outcomes);
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamHurtsAPlayerInItsWayAndNoAnimal(GameTestHelper helper) {
        BlockPos from = new BlockPos(2, BEAM_Y, 30);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(from.east(3))));
        helper.getLevel().addFreshEntity(player);
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, from.east(6));

        BeamLoss.fire(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(from.east(10)), 8);
        float playerLost = player.getMaxHealth() - player.getHealth();
        float cowLost = cow.getMaxHealth() - cow.getHealth();

        player.discard();
        cow.discard();
        helper.assertTrue(playerLost == BeamLoss.DAMAGE && cowLost == 0, "player lost " + playerLost + ", cow lost " + cowLost);
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void lostBeamNeverReadsAnUnloadedChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos far = helper.absolutePos(new BlockPos(2, BEAM_Y, 30)).offset(200_000, 0, 0);
        helper.assertTrue(!level.isLoaded(far.east()), "fixture: a chunk far away is not loaded");

        BeamLoss.Outcome outcome = BeamLoss.fire(level, far, far.east(10), 8);

        helper.assertTrue(outcome.end() == BeamLoss.End.UNLOADED && outcome.cells() == 0, "The trace stops at the first unloaded cell: " + outcome);
        helper.assertTrue(!level.isLoaded(far.east()), "and never loads it");
        helper.succeed();
    }

    // ---- unloaded chunks -------------------------------------------------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void ringKeepsRunningWhenItsPylonsCannotBeRead(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong collisionsAtWipe = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (collisionsAtWipe.get() < 0 && injector.runState() == RunState.COLLIDING) {
                collisionsAtWipe.set(injector.collisions());
                for (BlockPos head : rig.heads()) {
                    wipeSilently(helper.getLevel(), helper.absolutePos(head));
                }
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(collisionsAtWipe.get() >= 0 && injector.collisions() >= collisionsAtWipe.get() + 2,
                    "The run never reads its pylons, so it goes on: " + injector.runStatus().getString());
            helper.assertTrue(injector.runState() == RunState.COLLIDING, "still colliding");
        });
    }

    /** Changes a block the way nothing in a loaded world can: no update, no event, as if its chunk were not there. */
    private static void wipeSilently(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15,
                Blocks.AIR.defaultBlockState());
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 400)
    public static void detectorInAnUnloadedChunkIdlesAndTakesNothing(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong idleFrom = new AtomicLong(-1);
        AtomicLong ironAtIdle = new AtomicLong();
        AtomicLong collisionsAtIdle = new AtomicLong();
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            if (idleFrom.get() < 0 && injector.collisions() >= 1) {
                idleFrom.set(now);
                ironAtIdle.set(iron(injector));
                collisionsAtIdle.set(injector.collisions());
                injector.detectorLoadedCheck((level, pos) -> false);
            }
            if (idleFrom.get() > 0 && now == idleFrom.get() + 60) {
                helper.assertTrue(injector.collisions() == collisionsAtIdle.get() && iron(injector) == ironAtIdle.get(),
                        "An unloaded detector takes no input and gives no output");
                helper.assertTrue(injector.runState() == RunState.COLLIDING, "The ring keeps its beam");
                injector.detectorLoadedCheck(ServerLevel::isLoaded);
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(idleFrom.get() > 0 && helper.getLevel().getGameTime() > idleFrom.get() + 60
                && injector.collisions() > collisionsAtIdle.get(), "Collisions resume once the detector loads"));
    }

    // ---- dupe suite (research rule R13) ----------------------------------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void breakingTheInjectorMidRunDropsItsInputsOnce(GameTestHelper helper) {
        Rig rig = rig(helper, 20);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong left = new AtomicLong(-1);
        AtomicLong made = new AtomicLong();
        helper.onEachTick(() -> {
            if (left.get() < 0 && injector.collisions() >= 2) {
                left.set(iron(injector));
                made.set(diamonds(rig.detector()));
                helper.getLevel().destroyBlock(helper.absolutePos(INJECTOR), false);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(left.get() >= 0, "waiting for the run");
            helper.assertTrue(dropped(helper, INJECTOR, Items.IRON_INGOT, 4) == left.get(), "The Injector drops its iron once: "
                    + dropped(helper, INJECTOR, Items.IRON_INGOT, 4) + " of " + left.get());
            helper.assertTrue(left.get() + made.get() == 20 && diamonds(rig.detector()) == made.get(), "Iron in = iron left + diamonds out");
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void explodingTheInjectorMidRunNeverDuplicatesItems(GameTestHelper helper) {
        Rig rig = rig(helper, 20);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong made = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (made.get() < 0 && injector.collisions() >= 2) {
                made.set(diamonds(rig.detector()));
                BlockPos centre = helper.absolutePos(INJECTOR.south());
                helper.getLevel().explode(null, centre.getX() + 0.5, centre.getY() + 0.5, centre.getZ() + 0.5, 8, Level.ExplosionInteraction.BLOCK);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(made.get() >= 0, "waiting for the run");
            helper.assertBlockNotPresent(ModBlocks.PARTICLE_INJECTOR.get(), INJECTOR);
            int iron = dropped(helper, INJECTOR, Items.IRON_INGOT, 6);
            helper.assertTrue(iron + made.get() <= 20 && iron > 0, "No iron is duplicated: " + iron + " dropped, " + made.get() + " used");
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void breakingTheDetectorMidRunDropsItsOutputOnce(GameTestHelper helper) {
        Rig rig = rig(helper, 20);
        InjectorBlockEntity injector = rig.injector();
        AtomicLong made = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (made.get() < 0 && injector.collisions() >= 2) {
                made.set(diamonds(rig.detector()));
                helper.getLevel().destroyBlock(helper.absolutePos(CORE), false);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(made.get() >= 0, "waiting for the run");
            helper.assertTrue(dropped(helper, CORE, Items.DIAMOND, 4) == made.get(), "The detector drops its diamonds once: "
                    + dropped(helper, CORE, Items.DIAMOND, 4) + " of " + made.get());
            helper.assertTrue(injector.collisions() == made.get(), "No collision without its detector");
            helper.assertTrue(iron(injector) + made.get() == 20, "Iron in = iron left + diamonds out");
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void savedAndReloadedMidRunTheRunGoesOnWithTheSameCounts(GameTestHelper helper) {
        Rig rig = rig(helper, 20);
        InjectorBlockEntity injector = rig.injector();
        List<InjectorBlockEntity> reloaded = new ArrayList<>();
        AtomicLong at = new AtomicLong(-1);
        helper.onEachTick(() -> {
            if (reloaded.isEmpty() && injector.collisions() >= 2) {
                CompoundTag saved = injector.saveWithFullMetadata(helper.getLevel().registryAccess());
                InjectorBlockEntity fresh = new InjectorBlockEntity(injector.getBlockPos(), injector.getBlockState());
                fresh.loadWithComponents(saved, helper.getLevel().registryAccess());
                helper.getLevel().setBlockEntity(fresh);
                at.set(fresh.collisions());
                reloaded.add(fresh);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(!reloaded.isEmpty(), "waiting for the run");
            InjectorBlockEntity fresh = (InjectorBlockEntity) helper.getBlockEntity(INJECTOR);
            helper.assertTrue(fresh.runState() == RunState.COLLIDING && fresh.collisions() >= at.get() + 2,
                    "The reloaded Injector keeps colliding: " + fresh.runStatus().getString());
            helper.assertTrue(iron(fresh) + diamonds(rig.detector()) == 20, "Iron in = iron left + diamonds out after reload");
        });
    }

    // ---- recipes ---------------------------------------------------------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM)
    public static void acceleratorRecipeReadsEnergyFocusAndDetectorFromItsFile(GameTestHelper helper) {
        String json = """
                {"type": "arffornia:accelerator", "stage": "arffornia:stage/9",
                 "ingredients": [{"ingredient": {"item": "minecraft:iron_ingot"}, "count": 2}],
                 "fluid": {"ingredient": {"fluid": "minecraft:water"}, "amount": 250},
                 "detector": "arffornia:calorimeter", "energy": 250, "focus": 2,
                 "results": [{"id": "minecraft:diamond", "count": 1}]}""";

        Recipe<?> parsed = Recipe.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE),
                JsonParser.parseString(json)).getOrThrow();

        helper.assertTrue(parsed instanceof AcceleratorRecipe, "Parsed as an accelerator recipe: " + parsed);
        AcceleratorRecipe recipe = (AcceleratorRecipe) parsed;
        helper.assertTrue(recipe.energy() == 250 && recipe.focus() == 2 && recipe.detector().getPath().equals("calorimeter")
                && recipe.fluid().orElseThrow().amount() == 250 && recipe.stage().orElseThrow().equals("arffornia:stage/9"),
                "Every need is read: " + recipe);
        helper.assertTrue(recipe.matches(new MachineRecipeInput(List.of(new ItemStack(Items.IRON_INGOT, 2))), helper.getLevel()),
                "Two iron match");
        helper.succeed();
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 200)
    public static void ringBelowTheRecipeEnergyNeverStarts(GameTestHelper helper) {
        Rig rig = rig(helper, 4);
        InjectorBlockEntity injector = rig.injector();
        BlockPos pos = helper.absolutePos(rig.heads().get(4));
        rig.player().moveTo(pos.getX() + 2, pos.getY(), pos.getZ());
        PylonConfig.apply(rig.player(), pos, PylonRole.GUIDE, 1, 0, false);
        BlockPos first = helper.absolutePos(rig.heads().get(0));
        rig.player().moveTo(first.getX() + 2, first.getY(), first.getZ());
        PylonConfig.apply(rig.player(), first, PylonRole.BOOSTER, 1, 0, false);

        helper.runAfterDelay(100, () -> {
            helper.assertTrue(injector.runRing().energyCeiling() < RECIPE_ENERGY, "fixture: ceiling under 100, got " + injector.runRing().energyCeiling());
            helper.assertTrue(injector.runState() == RunState.READY && injector.collisions() == 0 && iron(injector) == 4,
                    "A ring that cannot reach the recipe's energy does not start: " + injector.runStatus().getString());
            helper.succeed();
        });
    }

    // ---- what the client animates (spec 022 FX) and the run's cost ---------------------------------------------------

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 200)
    public static void spinUpSyncTellsTheClientTheTickCollisionsStartAndTheBeamColour(GameTestHelper helper) {
        Rig rig = rig(helper, 8);
        InjectorBlockEntity injector = rig.injector();
        ServerLevel level = helper.getLevel();
        AtomicLong predicted = new AtomicLong(-1);
        AtomicLong colliding = new AtomicLong(-1);
        List<String> detector = new ArrayList<>();
        helper.onEachTick(() -> {
            if (injector.runState() == RunState.SPIN_UP && predicted.get() < 0) {
                CompoundTag sync = injector.getUpdateTag(level.registryAccess());
                predicted.set(sync.getLong("spinEnd"));
                detector.add(sync.getString("beamDetector"));
            }
            if (injector.runState() == RunState.COLLIDING && colliding.get() < 0) {
                colliding.set(level.getGameTime());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(colliding.get() > 0, "still spinning up: " + injector.runStatus().getString());
            helper.assertTrue(Math.abs(predicted.get() - colliding.get()) <= 1,
                    "The spin-up sync predicts collisions at tick " + predicted.get() + ", they started at " + colliding.get());
            helper.assertTrue(detector.equals(List.of("arffornia:spectrometer")), "The sync names the recipe's detector, got " + detector);
        });
    }

    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void beamLossSyncTellsTheClientWhereTheBeamLeftAndWhatItHit(GameTestHelper helper) {
        Rig rig = rig(helper, 32);
        InjectorBlockEntity injector = rig.injector();
        BlockPos target = new BlockPos(20, BEAM_Y, 20);
        AtomicBoolean broken = new AtomicBoolean();
        helper.onEachTick(() -> {
            if (!broken.get() && injector.runState() == RunState.COLLIDING) {
                broken.set(true);
                helper.setBlock(target, Blocks.COBBLESTONE);
                helper.getLevel().destroyBlock(helper.absolutePos(rig.heads().get(4)), false);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(injector.runState() == RunState.BEAM_LOSS, "Breaking a pylon mid-run loses the beam, state " + injector.runState());
            CompoundTag sync = injector.getUpdateTag(helper.getLevel().registryAccess());
            helper.assertTrue(BlockPos.of(sync.getLong("lossFrom")).equals(helper.absolutePos(rig.heads().get(3))),
                    "The beam leaves at the last pylon before the break");
            helper.assertTrue(BlockPos.of(sync.getLong("lossEnd")).equals(helper.absolutePos(target)) && sync.getBoolean("lossHit"),
                    "The sync points the flare at the block it broke");
        });
    }

    /**
     * The spec's "spark profile of 5 rings", run as a timed GameTest while the preview server is off: a colliding
     * ring's tick is timed and multiplied by five, against the budget of 0.02 ms per accelerator; one state sync's
     * size is logged.
     */
    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 300)
    public static void fiveCollidingRingsStayWithinTheServerTickBudget(GameTestHelper helper) {
        Rig rig = rig(helper, 64);
        InjectorBlockEntity injector = rig.injector();
        ServerLevel level = helper.getLevel();
        helper.succeedWhen(() -> {
            helper.assertTrue(injector.runState() == RunState.COLLIDING, "waiting for collisions: " + injector.runStatus().getString());
            int rings = 5;
            int ticksPerBatch = 100;
            int batches = 20;
            long nanos = 0;
            for (int batch = 0; batch < batches; batch++) {
                feed(injector, 0, 0);
                long started = System.nanoTime();
                for (int tick = 0; tick < ticksPerBatch * rings; tick++) {
                    injector.serverTick(level);
                }
                nanos += System.nanoTime() - started;
            }
            double perRing = nanos / (double) (batches * ticksPerBatch * rings);
            int syncBytes = injector.getUpdateTag(level.registryAccess()).sizeInBytes();
            Arffornia.LOGGER.info("Accelerator budget: 5 colliding rings cost {} us per server tick ({} us each); a state sync is {} bytes",
                    String.format("%.2f", perRing * rings / 1_000), String.format("%.2f", perRing / 1_000), syncBytes);
            helper.assertTrue(injector.runState() == RunState.COLLIDING, "fixture: still colliding after the timing, " + injector.runStatus().getString());
            helper.assertTrue(perRing < 20_000, "A running ring must cost under 0.02 ms per tick, took " + perRing / 1_000 + " us");
        });
    }

    /** D9: a Detector formed by another team on the beam line blocks it, like any block in the way. */
    @GameTest(batch = BATCH, template = PLATFORM)
    public static void anotherTeamsDetectorOnTheBeamIsNotUsed(GameTestHelper helper) {
        registerRecipe(helper);
        FakePlayer owner = AcceleratorRingGameTests.player(helper, 8);
        FakePlayer stranger = AcceleratorRingGameTests.player(helper, 8);
        InjectorBlockEntity injector = AcceleratorRingGameTests.injector(helper, owner);
        DetectorBlockEntity theirs = detector(helper, CORE, stranger);
        List<BlockPos> heads = AcceleratorRingGameTests.octagon(helper, owner);

        List<RingValidator.Issue> refusals = new ArrayList<>();
        BlockPos from = AcceleratorRingGameTests.INJECTOR;
        for (BlockPos node : heads) {
            Optional.ofNullable(injector.link(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(node)).issue()).ifPresent(refusals::add);
            from = node;
        }
        Optional.ofNullable(injector.link(helper.getLevel(), helper.absolutePos(from), helper.absolutePos(AcceleratorRingGameTests.INJECTOR)).issue())
                .ifPresent(refusals::add);

        helper.assertTrue(injector.ringState().detectors().isEmpty(), "Another team's detector must not join the ring, got " + injector.ringState());
        helper.assertTrue(refusals.stream().anyMatch(issue -> issue.problem() == RingValidator.Problem.BLOCKED),
                "It blocks the beam, got " + refusals);
        helper.assertFalse(injector.ringState().valid(), "The ring cannot run through it");
        helper.assertTrue(theirs.isFormed(), "fixture: their detector is formed");
        helper.succeed();
    }

    /** A ring saved before the Detector team rule is checked again on load, so another team's Detector stops counting. */
    @GameTest(batch = BATCH, template = PLATFORM, timeoutTicks = 100)
    public static void aRingSavedBeforeTheDetectorRuleIsRecheckedOnLoad(GameTestHelper helper) {
        Rig rig = rig(helper, 0);
        InjectorBlockEntity injector = rig.injector();
        CompoundTag saved = injector.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.remove("segmentRules");
        long otherTeam = AcceleratorRingGameTests.player(helper, 8).getData(ModAttachments.ACTIVE_PROGRESSION);
        rig.detector().linkToProgression(otherTeam);

        injector.loadWithComponents(saved, helper.getLevel().registryAccess());

        helper.succeedWhen(() -> helper.assertTrue(injector.ringState().detectors().isEmpty() && !injector.ringState().valid(),
                "The old save must be rechecked and the other team's Detector must block the beam, got " + injector.ringState()));
    }
}
