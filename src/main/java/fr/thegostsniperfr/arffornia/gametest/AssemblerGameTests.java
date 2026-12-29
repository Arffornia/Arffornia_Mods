package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.compat.create.CreateTestSupport;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Spec 028: the Assembler. It forms with each of its three drives (firebox, FE port, Create kinetic port),
 * stops without power, and makes every shipped part and the stage 2 and 3 basics from the real pack items.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AssemblerGameTests {
    private static final String PLATFORM = "platform";
    static final int CRAFT_TICKS = 200;
    private static final int CRAFT_TIMEOUT = CRAFT_TICKS * 2;
    /** An alternative that makes several parts takes as long per part as its base: up to 800 ticks a craft. */
    private static final int SLOW_CRAFT_TIMEOUT = CRAFT_TICKS * 5;
    private static final int FLUID_CAPACITY = 4_000;

    /** Front (north) row first, west to east; layers bottom to top. */
    private static final String[][] ASSEMBLER = {
            {"OCKCC", "FCCCD"},
            {"CCCCC", "CCCCC"},
            {"CCCCI", "CCCCC"},
    };
    /** The pivot: the front row is at z - 1, the back row at z, the bottom layer at y - 1. */
    private static final BlockPos ORIGIN = new BlockPos(2, 2, 2);
    static final BlockPos INPUT_PORT = new BlockPos(2, 1, -1);
    private static final BlockPos CONTROLLER = new BlockPos(0, -1, -1);
    private static final BlockPos DRIVE = new BlockPos(2, -1, 0);
    private static final BlockPos FLUID_PORT = new BlockPos(-2, -1, 0);
    /** Outside the structure, behind the drive (south of it). */
    private static final BlockPos MOTOR_BEHIND = new BlockPos(2, -1, 1);
    /** Outside the structure, beside the drive (east of it). */
    private static final BlockPos MOTOR_BESIDE = new BlockPos(3, -1, 0);

    private AssemblerGameTests() {
    }

    // ---- building --------------------------------------------------------------------------------------------------

    private static BlockState stateOf(char key, BlockState drive) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get().defaultBlockState();
            case 'K' -> ModBlocks.ASSEMBLER_CONTROLLER.get().defaultBlockState();
            case 'I' -> ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState();
            case 'O' -> ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState();
            case 'F' -> ModBlocks.FLUID_INPUT_PORT.get().defaultBlockState();
            case 'D' -> drive;
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    private static void build(GameTestHelper helper, Mirror mirror, Rotation rotation, BlockState drive) {
        for (int y = 0; y < ASSEMBLER.length; y++) {
            for (int z = 0; z < ASSEMBLER[y].length; z++) {
                for (int x = 0; x < ASSEMBLER[y][z].length(); x++) {
                    BlockPos relative = new BlockPos(x - 2, y - 1, z - 1);
                    helper.setBlock(at(mirror, rotation, relative), stateOf(ASSEMBLER[y][z].charAt(x), drive));
                }
            }
        }
    }

    private static BlockPos at(Mirror mirror, Rotation rotation, BlockPos relative) {
        return ORIGIN.offset(StructureTemplate.transform(relative, mirror, rotation, BlockPos.ZERO));
    }

    static BlockPos at(BlockPos relative) {
        return at(Mirror.NONE, Rotation.NONE, relative);
    }

    private static Block kineticPort() {
        Block port = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("arffornia:kinetic_input_port"));
        if (port == Blocks.AIR) {
            throw new IllegalStateException("arffornia:kinetic_input_port should be registered with Create loaded");
        }
        return port;
    }

    private static BlockState kineticPort(Direction.Axis axis) {
        return kineticPort().defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    private static BlockState firebox() {
        return ModBlocks.FIREBOX.get().defaultBlockState();
    }

    private static BlockState energyPort() {
        return ModBlocks.ENERGY_INPUT_PORT.get().defaultBlockState();
    }

    /** A creative motor at {@code relative}, its shaft facing {@code towardsPort}, turning at {@code rpm}. */
    private static void motor(GameTestHelper helper, BlockPos relative, Direction towardsPort, int rpm) {
        Block motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor"));
        helper.assertTrue(motor != Blocks.AIR, "create:creative_motor should be registered");
        helper.setBlock(relative, motor.defaultBlockState().setValue(BlockStateProperties.FACING, towardsPort));
        CreateTestSupport.setMotorSpeed(helper.getLevel(), helper.absolutePos(relative), rpm);
    }

    // Every fake player keeps advancement progress for the whole pack until the server stops; one shared profile keeps
    // the suite inside the heap. Tests only use it in their first tick, so sharing is safe.
    private static final GameProfile OWNER = new GameProfile(UUID.nameUUIDFromBytes("arffornia-assembler-owner".getBytes(StandardCharsets.UTF_8)), "assembler_owner");

    static FakePlayer player(GameTestHelper helper) {
        int id = GameTestIds.next();
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), OWNER);
        Vec3 pos = helper.absoluteVec(new Vec3(2.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static Multiblocks.Result wrench(GameTestHelper helper, BlockPos relative) {
        return Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(relative), player(helper)).orElseThrow();
    }

    private static AssemblerBlockEntity formed(GameTestHelper helper, Mirror mirror, Rotation rotation, BlockState drive) {
        build(helper, mirror, rotation, drive);
        BlockPos controller = at(mirror, rotation, CONTROLLER);
        Multiblocks.Result result = wrench(helper, controller);
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Assembler should form with " + drive + ", got " + result);
        helper.assertTrue(helper.getBlockState(controller).is(ModBlocks.ASSEMBLER.get()),
                "The controller should become the formed Assembler, got " + helper.getBlockState(controller));
        return (AssemblerBlockEntity) helper.getBlockEntity(controller);
    }

    private static AssemblerBlockEntity formed(GameTestHelper helper, BlockState drive) {
        return formed(helper, Mirror.NONE, Rotation.NONE, drive);
    }

    /** An Assembler on FE: a full buffer, as if a generator fed its energy port. */
    static AssemblerBlockEntity powered(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, energyPort());
        machine.energy().setEnergy(machine.energy().getMaxEnergyStored());
        return machine;
    }

    /** An Assembler on a firebox holding one coal: enough for eight crafts. */
    private static AssemblerBlockEntity fired(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, firebox());
        insert(helper, at(DRIVE), new ItemStack(Items.COAL));
        return machine;
    }

    private static <T> T capability(GameTestHelper helper, BlockCapability<T, Direction> capability, BlockPos relative, Direction side) {
        return helper.getLevel().getCapability(capability, helper.absolutePos(relative), side);
    }

    static <T> T capability(GameTestHelper helper, BlockCapability<T, Direction> capability, BlockPos relative) {
        return capability(helper, capability, relative, Direction.UP);
    }

    static void insert(GameTestHelper helper, BlockPos port, ItemStack... stacks) {
        IItemHandler handler = capability(helper, Capabilities.ItemHandler.BLOCK, port);
        helper.assertTrue(handler != null, "The port at " + port + " should take items");
        for (ItemStack stack : stacks) {
            ItemStack rest = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !rest.isEmpty(); slot++) {
                rest = handler.insertItem(slot, rest, false);
            }
            helper.assertTrue(rest.isEmpty(), "The port should take " + stack);
        }
    }

    static void fillTar(GameTestHelper helper, int amount) {
        IFluidHandler port = capability(helper, Capabilities.FluidHandler.BLOCK, at(FLUID_PORT));
        helper.assertTrue(port != null, "The fluid input port should take fluid");
        int filled = port.fill(new FluidStack(ModFluids.WOOD_TAR.get(), amount), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled == amount, "The port should take " + amount + " mB of tar, took " + filled);
    }

    static ItemStack output(AssemblerBlockEntity machine) {
        return machine.items().getStackInSlot(MachineTypes.ASSEMBLER.layout().outputSlot(0));
    }

    static int inputCount(AssemblerBlockEntity machine, Item item) {
        int count = 0;
        for (int slot = 0; slot < 4; slot++) {
            ItemStack stack = machine.items().getStackInSlot(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) {
            throw new IllegalStateException(id + " should be registered by the pack mods");
        }
        return item;
    }

    /** The first item of a {@code c:} tag, from whichever pack mod fills it. */
    static Item fromTag(String tag) {
        TagKey<Item> key = TagKey.create(Registries.ITEM, ResourceLocation.parse(tag));
        return BuiltInRegistries.ITEM.getTag(key).flatMap(set -> set.stream().findFirst())
                .orElseThrow(() -> new IllegalStateException("no item in " + tag)).value();
    }

    static void succeedWhenMade(GameTestHelper helper, AssemblerBlockEntity machine, ItemStack expected) {
        helper.succeedWhen(() -> {
            ItemStack made = output(machine);
            helper.assertTrue(made.is(expected.getItem()) && made.getCount() == expected.getCount(),
                    "Expected " + expected + ", got " + made + " (" + machine.status() + ")");
        });
    }

    /** Asserts the Assembler made {@code expected} with coal alone: no FE in its buffer and no Create block anywhere. */
    private static void succeedWhenMadeOnFireOnly(GameTestHelper helper, AssemblerBlockEntity machine, ItemStack expected) {
        helper.forEveryBlockInStructure(absolute -> {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(helper.getLevel().getBlockState(absolute).getBlock());
            helper.assertFalse(id.getNamespace().equals("create"), "No Create block may be placed, found " + id + " at " + absolute);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(machine.energy().getEnergyStored() == 0, "No FE may be involved");
            ItemStack made = output(machine);
            helper.assertTrue(made.is(expected.getItem()) && made.getCount() == expected.getCount(),
                    "Expected " + expected + ", got " + made + " (" + machine.status() + ")");
        });
    }

    static void feedWaxedWire(GameTestHelper helper) {
        insert(helper, at(INPUT_PORT), waxedWireInputs());
    }

    private static ItemStack[] waxedWireInputs() {
        return new ItemStack[]{new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.STRING), new ItemStack(Items.HONEYCOMB)};
    }

    private static void assertStaysWithoutEnergy(GameTestHelper helper, AssemblerBlockEntity machine, int delay) {
        helper.runAfterDelay(delay, () -> {
            helper.assertTrue(machine.status() == MachineStatus.NO_ENERGY, "Expected NO_ENERGY, got " + machine.status());
            helper.assertTrue(inputCount(machine, Items.COPPER_INGOT) == 1 && output(machine).isEmpty(), "Nothing may be used or made");
            helper.succeed();
        });
    }

    // ---- formation -------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void assemblerFormsWithAnEnergyInputPortAsItsDrive(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, energyPort());

        helper.assertTrue(machine.type() == MachineTypes.ASSEMBLER, "The master should be an Assembler, got " + machine.type().id());
        helper.assertTrue(capability(helper, Capabilities.EnergyStorage.BLOCK, at(DRIVE)) != null, "The energy port should take FE");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assemblerFormsWithAFireboxAsItsDrive(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, firebox());

        helper.assertTrue(machine.fireboxes() == 1, "One firebox expected, got " + machine.fireboxes());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assemblerFormsWithAKineticInputPortTurnedFromBehind(GameTestHelper helper) {
        formed(helper, kineticPort(Direction.Axis.Z));

        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assemblerFormsWithAKineticInputPortTurnedFromTheSide(GameTestHelper helper) {
        formed(helper, kineticPort(Direction.Axis.X));

        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assemblerFormsTurnedAndMirrored(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, Mirror.FRONT_BACK, Rotation.CLOCKWISE_90, energyPort());

        helper.assertTrue(machine.type() == MachineTypes.ASSEMBLER, "A turned, mirrored Assembler should form");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void fireboxDriveFuelAcceptsCoal(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, firebox());

        ItemStack rest = machine.fuel().insertItem(0, new ItemStack(Items.COAL), false);

        helper.assertTrue(rest.isEmpty() && machine.fuel().getStackInSlot(0).is(Items.COAL), "The firebox should take coal, left " + rest);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "assembler_legacy_layout")
    public static void anAssemblerSavedWithTheOldLayoutIsMarkedToComeApartAndANewOneIsNot(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, firebox());
        var registries = helper.getLevel().registryAccess();
        CompoundTag current = machine.saveWithoutMetadata(registries);
        CompoundTag old = current.copy();
        old.remove("layout");

        machine.loadWithComponents(old, registries);
        boolean oldIsLegacy = machine.legacyLayout();
        machine.loadWithComponents(current, registries);

        helper.assertTrue(oldIsLegacy, "A save without a layout predates the long Assembler");
        helper.assertFalse(machine.legacyLayout(), "An Assembler saved with the current layout must stay formed");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void theUpdateTagCarriesTheItemsOfTheCraftThenThePartInTheOutput(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        helper.succeedWhen(() -> {
            AssemblerBlockEntity client = new AssemblerBlockEntity(machine.getBlockPos(), machine.getBlockState());
            client.loadWithComponents(machine.getUpdateTag(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            helper.assertTrue(client.shownInputs().size() == 2 && client.shownInputs().stream().allMatch(shown ->
                    Arrays.stream(waxedWireInputs()).anyMatch(input -> input.is(shown.getItem()))), "The line should show two inputs, got " + client.shownInputs());
            helper.assertTrue(client.shownResult().is(ModItems.WAXED_WIRE.get()) && client.shownOutput().is(ModItems.WAXED_WIRE.get()),
                    "The line should show the part, then the output, got " + client.shownResult() + " and " + client.shownOutput());
        });
    }

    // ---- power -----------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void fireboxWithoutCoalLeavesTheAssemblerWithoutEnergy(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, firebox());
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        assertStaysWithoutEnergy(helper, machine, 40);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void energyPortWithAnEmptyBufferLeavesTheAssemblerWithoutEnergy(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, energyPort());
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        assertStaysWithoutEnergy(helper, machine, 40);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void kineticPortWithoutRotationLeavesTheAssemblerWithoutEnergy(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        assertStaysWithoutEnergy(helper, machine, 40);
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortUnder32RpmStaysWithoutEnergy(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        motor(helper, at(MOTOR_BEHIND), Direction.NORTH, KineticDrive.MIN_RPM - 1);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        assertStaysWithoutEnergy(helper, machine, CRAFT_TICKS + 40);
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortAt64RpmMakesThePart(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        motor(helper, at(MOTOR_BEHIND), Direction.NORTH, 64);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        succeedWhenMade(helper, machine, new ItemStack(ModItems.WAXED_WIRE.get(), 4));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortAtExactly32RpmMakesThePart(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        motor(helper, at(MOTOR_BEHIND), Direction.NORTH, KineticDrive.MIN_RPM);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        succeedWhenMade(helper, machine, new ItemStack(ModItems.WAXED_WIRE.get(), 4));
    }

    @GameTest(template = "platform_wide", timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortTurnedFromTheSideAt64RpmMakesThePart(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.X));
        motor(helper, at(MOTOR_BESIDE), Direction.WEST, 64);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        succeedWhenMade(helper, machine, new ItemStack(ModItems.WAXED_WIRE.get(), 4));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortWithItsBackToTheMotorMakesThePart(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, CreateTestSupport.kineticPort(Direction.NORTH));
        motor(helper, at(MOTOR_BEHIND), Direction.NORTH, 64);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        succeedWhenMade(helper, machine, new ItemStack(ModItems.WAXED_WIRE.get(), 4));
    }

    @GameTest(template = PLATFORM)
    public static void assemblerSavedBeforePortsHadAFrontGivesItsPortBackWhole(GameTestHelper helper) {
        formed(helper, energyPort());
        BlockEntity port = helper.getBlockEntity(at(INPUT_PORT));
        CompoundTag saved = port.saveWithFullMetadata(helper.getLevel().registryAccess());
        saved.getCompound("original").remove("Properties");

        port.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(capability(helper, Capabilities.ItemHandler.BLOCK, at(INPUT_PORT)) != null, "The port should still take items");
        helper.destroyBlock(at(new BlockPos(0, 1, 0)));

        helper.assertBlockPresent(ModBlocks.ITEM_INPUT_PORT.get(), at(INPUT_PORT));
        helper.assertBlockPresent(ModBlocks.ASSEMBLER_CONTROLLER.get(), at(CONTROLLER));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void fireboxWithCoalRunsACraft(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 3), new ItemStack(item("create:cogwheel")));

        helper.succeedWhen(() -> {
            helper.assertTrue(machine.energy().getEnergyStored() == 0, "No FE may be involved");
            helper.assertTrue(output(machine).is(ModItems.STEEL_GEAR.get()), "A steel gear expected, got " + output(machine) + " (" + machine.status() + ")");
            helper.assertTrue(machine.fuel().getStackInSlot(0).isEmpty(), "The coal should be burning");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void energyPortWithAFullBufferRunsACraft(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        int full = machine.energy().getMaxEnergyStored();
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        helper.succeedWhen(() -> {
            ItemStack made = output(machine);
            helper.assertTrue(made.is(ModItems.WAXED_WIRE.get()) && made.getCount() == 4,
                    "4 waxed wire expected, got " + made + " (" + machine.status() + ")");
            helper.assertTrue(machine.energy().getEnergyStored() < full, "The craft should draw FE");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void assemblerRunsWhileCrafting(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(machine.status() == MachineStatus.RUNNING, "Expected RUNNING mid-craft, got " + machine.status());
            helper.succeed();
        });
    }

    // ---- fluid -----------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void fluidInputPortTakesWoodTarUpTo4000mB(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, energyPort());
        IFluidHandler port = capability(helper, Capabilities.FluidHandler.BLOCK, at(FLUID_PORT), Direction.SOUTH);
        helper.assertTrue(port != null, "The fluid input port should take fluid");

        int filled = port.fill(new FluidStack(ModFluids.WOOD_TAR.get(), FLUID_CAPACITY + 1_000), IFluidHandler.FluidAction.EXECUTE);

        helper.assertTrue(AssemblerBlockEntity.FLUID_CAPACITY == FLUID_CAPACITY, "The tank should hold 4,000 mB");
        helper.assertTrue(filled == FLUID_CAPACITY, "The port should take 4,000 mB, took " + filled);
        helper.assertTrue(machine.fluidInput().getFluid().is(ModFluids.WOOD_TAR.get()) && machine.fluidInput().getFluidAmount() == FLUID_CAPACITY,
                "The tank should hold 4,000 mB of tar, holds " + machine.fluidInput().getFluid());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void tarredPlankDrainsExactly100mBOfTar(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        fillTar(helper, 1_000);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.OAK_PLANKS, 4));

        helper.succeedWhen(() -> {
            ItemStack made = output(machine);
            helper.assertTrue(made.is(ModItems.TARRED_PLANK.get()) && made.getCount() == 4,
                    "4 tarred planks expected, got " + made + " (" + machine.status() + ")");
            helper.assertTrue(machine.fluidInput().getFluidAmount() == 900, "Exactly 100 mB should be drained, left " + machine.fluidInput().getFluidAmount());
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void tarredPlankWaitsWithAnEmptyTank(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        int full = machine.energy().getMaxEnergyStored();
        insert(helper, at(INPUT_PORT), new ItemStack(Items.OAK_PLANKS, 4));

        helper.runAfterDelay(CRAFT_TICKS + 40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.NO_FLUID, "Expected NO_FLUID without tar, got " + machine.status());
            int missing = machine.data().get(MachineData.MISSING_FLUID);
            helper.assertTrue(missing == BuiltInRegistries.FLUID.getId(ModFluids.WOOD_TAR.get()), "The screen should name wood tar, got " + BuiltInRegistries.FLUID.byId(missing));
            helper.assertTrue(inputCount(machine, Items.OAK_PLANKS) == 4 && output(machine).isEmpty(), "The planks must stay and nothing be made");
            helper.assertTrue(machine.energy().getEnergyStored() == full, "No FE may be drawn");
            helper.succeed();
        });
    }

    // ---- part recipes ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesTarredPlanksFromPlanksAndTar(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        fillTar(helper, 100);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.SPRUCE_PLANKS, 4));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.TARRED_PLANK.get(), 4));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesABushedHubFromAShaftCopperAndTar(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        fillTar(helper, 50);
        insert(helper, at(INPUT_PORT), new ItemStack(item("create:shaft")), new ItemStack(Items.COPPER_INGOT, 2));

        helper.succeedWhen(() -> {
            ItemStack made = output(machine);
            helper.assertTrue(made.is(ModItems.BUSHED_HUB.get()) && made.getCount() == 1,
                    "A bushed hub expected, got " + made + " (" + machine.status() + ")");
            helper.assertTrue(machine.fluidInput().isEmpty(), "The 50 mB of tar should be used");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesASteelGearFromBlisterSteelAndACogwheel(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 3), new ItemStack(item("create:cogwheel")));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.STEEL_GEAR.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesWaxedWireOnAFireboxWithoutCreate(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.WAXED_WIRE.get(), 4));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesAThermopileOnAFireboxWithoutCreate(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(Items.IRON_INGOT),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.THERMOPILE.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesACrusherJawOnAFireboxWithoutCreate(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 2), new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.CRUSHER_JAW.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerMakesACrystalDetectorOnAFireboxWithoutCreate(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.GALENA_CRYSTAL.get()), new ItemStack(ModItems.WAXED_WIRE.get()),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.CRYSTAL_DETECTOR.get(), 1));
    }

    // ---- stage 2 and 3 basics: the base recipe on a firebox, then the alternative of the mods outside the slice -------

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void assemblerHammersAnIronSheetFromTwoIngots(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.IRON_INGOT, 2));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(item("create:iron_sheet"), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void polymerPlateBaseIsPaperLaminatedWithTarOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        fillTar(helper, 100);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.PAPER, 3));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.POLYMER_PLATE.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = SLOW_CRAFT_TIMEOUT)
    public static void polymerPlateAlternativeUsesIndustrialForegoingPlastic(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("industrialforegoing:plastic"), 2), new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.PAPER, 2));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.POLYMER_PLATE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void energyLatticeBaseIsADryPileOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.OSMIUM_LATTICE.get(), 2), new ItemStack(Items.COPPER_INGOT, 4),
                new ItemStack(fromTag("c:ingots/zinc"), 2), new ItemStack(Items.PAPER, 2));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.ENERGY_LATTICE.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = SLOW_CRAFT_TIMEOUT)
    public static void energyLatticeAlternativeUsesAnEnergyCellAndAnOritechBattery(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("ae2:energy_cell")), new ItemStack(item("oritech:basic_battery")),
                new ItemStack(ModItems.OSMIUM_LATTICE.get(), 3));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.ENERGY_LATTICE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void machineCorePackBaseIsAWoundDynamoOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.DRIVE_CORE.get(), 2), new ItemStack(ModItems.STEEL_GEAR.get()),
                new ItemStack(ModItems.WAXED_WIRE.get(), 4), new ItemStack(Items.IRON_INGOT, 2));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.MACHINE_CORE_PACK.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void machineCorePackAlternativeUsesAnOritechCoreAndMotor(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("oritech:machine_core_2")), new ItemStack(item("oritech:motor")),
                new ItemStack(ModItems.DRIVE_CORE.get(), 3), new ItemStack(ModItems.WAXED_WIRE.get(), 4));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.MACHINE_CORE_PACK.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void growthMatrixBaseIsBoneMealAndCropsOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.BONE_MEAL, 6), new ItemStack(Items.CARROT, 2),
                new ItemStack(ModItems.CHARGED_LENS.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.GROWTH_MATRIX.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = SLOW_CRAFT_TIMEOUT)
    public static void growthMatrixAlternativeUsesEssenceAndIndustrialForegoingFertilizer(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("mysticalagriculture:inferium_essence"), 4),
                new ItemStack(item("industrialforegoing:fertilizer"), 2), new ItemStack(Items.POTATO, 2),
                new ItemStack(ModItems.CHARGED_LENS.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.GROWTH_MATRIX.get(), 4));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void pressureFrameBaseIsCrucibleSteelAndGunmetalOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.POLYMER_PLATE.get(), 2), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.PRESSURE_FRAME.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void pressureFrameAlternativeUsesCompressedIronAndSteel(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("pneumaticcraft:ingot_iron_compressed"), 2),
                new ItemStack(ModItems.POLYMER_PLATE.get(), 2), new ItemStack(fromTag("c:ingots/steel")));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.PRESSURE_FRAME.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void powerPackBaseIsLatticesAnEnergyCellAndWireOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.ENERGY_LATTICE.get(), 2), new ItemStack(item("ae2:energy_cell")),
                new ItemStack(ModItems.WAXED_WIRE.get(), 4), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 2));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.POWER_PACK.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void powerPackAlternativeUsesAnOritechBatteryAndFerricore(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.ENERGY_LATTICE.get(), 2), new ItemStack(item("oritech:advanced_battery")),
                new ItemStack(item("justdirethings:ferricore_ingot")));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.POWER_PACK.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void mobMatrixBaseIsMobDropsEssenceAndCrucibleSteelOnAFirebox(GameTestHelper helper) {
        AssemblerBlockEntity machine = fired(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.BONE, 2), new ItemStack(Items.ROTTEN_FLESH, 2),
                new ItemStack(item("mysticalagriculture:inferium_essence"), 2), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get()));

        succeedWhenMadeOnFireOnly(helper, machine, new ItemStack(ModItems.MOB_MATRIX.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = SLOW_CRAFT_TIMEOUT)
    public static void mobMatrixAlternativeUsesFerricore(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.BONE, 3), new ItemStack(Items.ROTTEN_FLESH, 3),
                new ItemStack(item("mysticalagriculture:inferium_essence"), 3), new ItemStack(item("justdirethings:ferricore_ingot")));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.MOB_MATRIX.get(), 2));
    }

    // ---- combos: the base recipe still runs without the combo input (the firebox tests above), the combo gives more --

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void constantanGivesTwoThermopilesInsteadOfOne(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(fromTag("c:ingots/constantan")),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.THERMOPILE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void thermopileBaseRecipeRunsWithoutConstantanOnFe(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(Items.IRON_INGOT),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.THERMOPILE.get(), 1));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void chargedCertusGivesTwoCrystalDetectorsInsteadOfOne(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(item("ae2:charged_certus_quartz_crystal")), new ItemStack(ModItems.WAXED_WIRE.get()),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.CRYSTAL_DETECTOR.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void crystalDetectorBaseRecipeRunsWithoutCertusOnFe(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.GALENA_CRYSTAL.get()), new ItemStack(ModItems.WAXED_WIRE.get()),
                new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.CRYSTAL_DETECTOR.get(), 1));
    }

    // ---- combo against base: both recipes could run, the combo's larger yield wins ----------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void constantanWinsOverIronWhenBothAreLoaded(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(Items.IRON_INGOT),
                new ItemStack(fromTag("c:ingots/constantan")), new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.THERMOPILE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void chargedCertusWinsOverGalenaWhenBothAreLoaded(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.GALENA_CRYSTAL.get()), new ItemStack(item("ae2:charged_certus_quartz_crystal")),
                new ItemStack(ModItems.WAXED_WIRE.get()), new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        succeedWhenMade(helper, machine, new ItemStack(ModItems.CRYSTAL_DETECTOR.get(), 2));
    }

    /** A player fills the slots one by one: iron alone is already a recipe, but not the one they are loading. */
    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT + CRAFT_TICKS)
    public static void theFullerRecipeTakesOverFromTheIronSheetStartedWhileThePlayerWasLoading(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.IRON_INGOT, 2));

        helper.runAfterDelay(CRAFT_TICKS / 2, () -> {
            helper.assertTrue(machine.progress() > 0, "The iron sheet should have started");
            insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(ModItems.GUNMETAL_INGOT.get()));
            succeedWhenMade(helper, machine, new ItemStack(ModItems.THERMOPILE.get()));
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void moreOfTheSameItemsMidCraftDoNotStartItOver(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.WAXED_WIRE.get(), 2), new ItemStack(Items.IRON_INGOT), new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        helper.runAfterDelay(CRAFT_TICKS / 2, () -> {
            int before = machine.progress();
            insert(helper, at(INPUT_PORT), new ItemStack(fromTag("c:ingots/constantan")), new ItemStack(Items.IRON_INGOT, 4));
            helper.runAfterDelay(5, () -> {
                helper.assertTrue(before > 0 && machine.progress() > before, "The craft went from " + before + " to " + machine.progress());
                helper.succeed();
            });
        });
    }

    // ---- kinetic port lifecycle --------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TIMEOUT)
    public static void kineticPortSlowedBelow32RpmMidCraftStopsTheAssembler(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        motor(helper, at(MOTOR_BEHIND), Direction.NORTH, 64);
        insert(helper, at(INPUT_PORT), waxedWireInputs());

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.RUNNING, "Expected RUNNING at 64 RPM, got " + machine.status());
            CreateTestSupport.setMotorSpeed(helper.getLevel(), helper.absolutePos(at(MOTOR_BEHIND)), KineticDrive.MIN_RPM / 2);
        });
        assertStaysWithoutEnergy(helper, machine, CRAFT_TICKS + 40);
    }

    @GameTest(template = PLATFORM)
    public static void breakingTheKineticPortTakesTheAssemblerApart(GameTestHelper helper) {
        formed(helper, kineticPort(Direction.Axis.Z));

        helper.destroyBlock(at(DRIVE));

        helper.assertTrue(helper.getBlockState(at(CONTROLLER)).is(ModBlocks.ASSEMBLER_CONTROLLER.get()),
                "The controller should be back after the port breaks, got " + helper.getBlockState(at(CONTROLLER)));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void kineticDrivesSurviveASaveAndReload(GameTestHelper helper) {
        AssemblerBlockEntity machine = formed(helper, kineticPort(Direction.Axis.Z));
        var registries = helper.getLevel().registryAccess();

        AssemblerBlockEntity reloaded = new AssemblerBlockEntity(machine.getBlockPos(), machine.getBlockState());
        reloaded.loadWithComponents(machine.saveWithoutMetadata(registries), registries);

        helper.assertTrue(reloaded.kineticDrives().equals(List.of(helper.absolutePos(at(DRIVE)))),
                "Expected the port as the kinetic drive after reload, got " + reloaded.kineticDrives());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void kineticPortCannotBeMovedByPistons(GameTestHelper helper) {
        helper.assertTrue(kineticPort().defaultBlockState().getPistonPushReaction() == PushReaction.BLOCK,
                "The kinetic port should refuse to be pushed");
        helper.assertTrue(kineticPort().defaultBlockState().is(BlockTags.create(ResourceLocation.parse("create:non_movable"))),
                "The kinetic port should be tagged create:non_movable");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void assemblerTankRefusesWater(GameTestHelper helper) {
        formed(helper, energyPort());
        IFluidHandler port = capability(helper, Capabilities.FluidHandler.BLOCK, at(FLUID_PORT), Direction.SOUTH);

        int filled = port.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);

        helper.assertTrue(filled == 0, "Water should not enter the Assembler tank, filled " + filled);
        helper.succeed();
    }
}
