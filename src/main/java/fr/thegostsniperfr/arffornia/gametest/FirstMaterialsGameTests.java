package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.graph.RecipeGraphDump;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.alloy.AlloyFurnaceBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.network.ClientboundMultiblocksPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Spec 028, Mods#206: the first Arffornia materials, wood tar, the firebox and the Smelter's fluid output port. Every
 * recipe here is the shipped one, run on a formed machine from the real pack items (Mekanism tin and lead, Create zinc,
 * Immersive Engineering coal coke).
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FirstMaterialsGameTests {
    private static final String PLATFORM = "platform";
    private static final String PLATFORM_WIDE = "platform_wide";
    private static final BlockPos CENTRE = new BlockPos(2, 2, 2);
    private static final int CRAFT_TICKS = 200;

    /** The coal-fired Smelter; D is its fuel hatch. */
    private static final String[][] SMELTER = {
            {"CDC", "OCC", "CCC"},
            {"BKB", "B#B", "BBB"},
            {"BBB", "BIB", "BBB"},
    };
    /** An Alloy Furnace kiln, which keeps the earlier Smelter layout; D is its energy port position. */
    private static final String[][] KILN = {
            {"CCC", "CCC", "CCC"},
            {"BKB", "O#I", "BDB"},
            {"BBB", "BBB", "BBB"},
    };
    private static final BlockPos CONTROLLER = new BlockPos(0, 0, -1);
    private static final BlockPos INPUT_PORT = new BlockPos(0, 1, 0);
    private static final BlockPos HATCH = new BlockPos(0, -1, -1);
    private static final BlockPos KILN_INPUT_PORT = new BlockPos(1, 0, 0);
    private static final BlockPos KILN_DRIVE = new BlockPos(0, 0, 1);
    /** The back-left brick of the middle layer, where the fluid output port goes. */
    private static final BlockPos MIDDLE_BRICK = new BlockPos(-1, 0, 1);
    private static final BlockPos OTHER_MIDDLE_BRICK = new BlockPos(1, 0, -1);
    private static final BlockPos TOP_BRICK = new BlockPos(1, 1, 1);

    private static final List<String> MATERIALS = List.of("tarred_plank", "bushed_hub", "blister_steel_ingot", "steel_gear",
            "crucible_steel_ingot", "gunmetal_ingot", "waxed_wire", "thermopile", "crusher_jaw", "galena_crystal", "crystal_detector");

    private FirstMaterialsGameTests() {
    }

    // ---- building --------------------------------------------------------------------------------------------------

    private static Block blockOf(char key, Block drive) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get();
            case 'B' -> Blocks.BRICKS;
            case '#' -> Blocks.MAGMA_BLOCK;
            case 'K' -> ModBlocks.SMELTER_CONTROLLER.get();
            case 'I' -> ModBlocks.ITEM_INPUT_PORT.get();
            case 'O' -> ModBlocks.ITEM_OUTPUT_PORT.get();
            case 'D' -> drive;
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    /** An Alloy Furnace kiln around {@code centre}, turned by {@code rotation}, with {@code drive} at its energy port position. */
    private static void buildKiln(GameTestHelper helper, BlockPos centre, Rotation rotation, Block drive) {
        build(helper, KILN, centre, rotation, drive);
    }

    /** A Smelter around {@link #CENTRE} with {@code drive} in its hatch. */
    private static void buildSmelter(GameTestHelper helper, Block drive) {
        build(helper, SMELTER, CENTRE, Rotation.NONE, drive);
    }

    private static void build(GameTestHelper helper, String[][] layers, BlockPos centre, Rotation rotation, Block drive) {
        for (int y = 0; y < layers.length; y++) {
            for (int z = 0; z < layers[y].length; z++) {
                for (int x = 0; x < layers[y][z].length(); x++) {
                    helper.setBlock(at(centre, rotation, new BlockPos(x - 1, y - 1, z - 1)), blockOf(layers[y][z].charAt(x), drive));
                }
            }
        }
    }

    private static BlockPos at(BlockPos centre, Rotation rotation, BlockPos relative) {
        return centre.offset(StructureTemplate.transform(relative, Mirror.NONE, rotation, BlockPos.ZERO));
    }

    private static BlockPos smelter(BlockPos relative) {
        return at(CENTRE, Rotation.NONE, relative);
    }

    // Every fake player keeps advancement progress for the whole pack until the server stops; two shared ones keep the
    // suite inside the heap. Tests only use them in their first tick, so sharing is safe.
    private static final GameProfile OWNER = new GameProfile(UUID.nameUUIDFromBytes("arffornia-materials-owner".getBytes(StandardCharsets.UTF_8)), "materials_owner");
    private static final GameProfile STRANGER = new GameProfile(UUID.nameUUIDFromBytes("arffornia-materials-stranger".getBytes(StandardCharsets.UTF_8)), "materials_stranger");

    private static FakePlayer player(GameTestHelper helper) {
        return player(helper, OWNER);
    }

    private static FakePlayer stranger(GameTestHelper helper) {
        return player(helper, STRANGER);
    }

    private static FakePlayer player(GameTestHelper helper, GameProfile profile) {
        int id = GameTestIds.next();
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), profile);
        Vec3 pos = helper.absoluteVec(new Vec3(2.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static Multiblocks.Result wrench(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        return Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(relative), player).orElseThrow();
    }

    /** A formed Smelter with {@code drive} in its hatch, and a fluid output port in a middle brick when asked. */
    private static MultiblockMachineBlockEntity formedSmelter(GameTestHelper helper, FakePlayer player, Block drive, boolean fluidPort) {
        buildSmelter(helper, drive);
        if (fluidPort) {
            helper.setBlock(smelter(MIDDLE_BRICK), ModBlocks.FLUID_OUTPUT_PORT.get());
        }
        Multiblocks.Result result = wrench(helper, player, smelter(CONTROLLER));
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Smelter should form, got " + result);
        return (MultiblockMachineBlockEntity) helper.getBlockEntity(smelter(CONTROLLER));
    }

    private static MultiblockMachineBlockEntity formedSmelter(GameTestHelper helper, Block drive, boolean fluidPort) {
        return formedSmelter(helper, player(helper), drive, fluidPort);
    }

    /** A Smelter whose energy buffer is full, so a test runs crafts without feeding the fire. */
    private static MultiblockMachineBlockEntity poweredSmelter(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);
        machine.energy().setEnergy(machine.energy().getMaxEnergyStored());
        return machine;
    }

    private static <T> T capability(GameTestHelper helper, net.neoforged.neoforge.capabilities.BlockCapability<T, Direction> capability, BlockPos relative) {
        return helper.getLevel().getCapability(capability, helper.absolutePos(relative), Direction.UP);
    }

    private static void insert(GameTestHelper helper, BlockPos port, ItemStack... stacks) {
        IItemHandler handler = capability(helper, Capabilities.ItemHandler.BLOCK, port);
        helper.assertTrue(handler != null, "The port at " + port + " should take items");
        for (ItemStack stack : stacks) {
            ItemStack rest = stack;
            for (int slot = 0; slot < handler.getSlots() && !rest.isEmpty(); slot++) {
                rest = handler.insertItem(slot, rest, false);
            }
            helper.assertTrue(rest.isEmpty(), "The port should take " + stack);
        }
    }

    private static ItemStack output(MultiblockMachineBlockEntity machine) {
        return machine.items().getStackInSlot(machine.type().layout().outputSlot(0));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static Item own(String path) {
        return item(Arffornia.MODID + ":" + path);
    }

    /** The first item of a {@code c:} tag, from whichever pack mod fills it. */
    private static Item fromTag(GameTestHelper helper, String tag) {
        TagKey<Item> key = TagKey.create(Registries.ITEM, ResourceLocation.parse(tag));
        return BuiltInRegistries.ITEM.getTag(key).flatMap(set -> set.stream().findFirst())
                .orElseThrow(() -> new IllegalStateException("no item in " + tag)).value();
    }

    private static void runsOnPoweredSmelter(GameTestHelper helper, ItemStack expected, ItemStack... inputs) {
        MultiblockMachineBlockEntity machine = poweredSmelter(helper);
        insert(helper, smelter(INPUT_PORT), inputs);
        helper.succeedWhen(() -> {
            ItemStack made = output(machine);
            helper.assertTrue(made.is(expected.getItem()) && made.getCount() == expected.getCount(),
                    "Expected " + expected + ", got " + made + " (" + machine.status() + ")");
        });
    }

    // ---- registration ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void materialsFluidAndFireboxAreRegisteredWithEnglishAndFrenchNames(GameTestHelper helper) {
        for (String id : MATERIALS) {
            helper.assertTrue(own(id) != Items.AIR, "Item arffornia:" + id + " should be registered");
        }
        helper.assertTrue(own("wood_tar_bucket") != Items.AIR, "The wood tar bucket should be registered");
        helper.assertTrue(BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "wood_tar")) == ModFluids.WOOD_TAR.get(),
                "The wood tar fluid should be registered");
        helper.assertTrue(ModFluids.WOOD_TAR.get().getBucket() == ModItems.WOOD_TAR_BUCKET.get(), "Wood tar should fill its own bucket");
        helper.assertTrue(own("firebox") instanceof net.minecraft.world.item.BlockItem, "The firebox should have a block item");

        List<String> keys = new java.util.ArrayList<>(MATERIALS.stream().map(id -> "item.arffornia." + id).toList());
        keys.addAll(List.of("item.arffornia.wood_tar_bucket", "fluid_type.arffornia.wood_tar", "block.arffornia.wood_tar",
                "block.arffornia.firebox", "gui.arffornia.machine.status.no_fluid_port"));
        for (String lang : List.of("en_us", "fr_fr")) {
            JsonObject names = lang(lang);
            for (String key : keys) {
                helper.assertTrue(names.has(key) && !names.get(key).getAsString().isBlank(), lang + " should name " + key);
            }
        }
        helper.succeed();
    }

    private static JsonObject lang(String code) {
        try (InputStream stream = FirstMaterialsGameTests.class.getResourceAsStream("/assets/arffornia/lang/" + code + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- recipe format ---------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void machineRecipeFluidsSurviveJsonAndNetworkRoundTrip(GameTestHelper helper) {
        String json = """
                {"type": "arffornia:machine", "machine": "arffornia:assembler",
                 "ingredients": [{"ingredient": {"item": "minecraft:stick"}, "count": 1}],
                 "fluid_ingredients": [{"fluid": "arffornia:wood_tar", "amount": 50}],
                 "results": [{"id": "minecraft:stone", "count": 1}],
                 "fluid_results": [{"fluid": "arffornia:wood_tar", "amount": 250}],
                 "energy": 2000, "time": 200}
                """;
        MachineRecipe recipe = roundTrip(helper, json);
        helper.assertTrue(recipe.fluidIngredients().size() == 1 && recipe.fluidIngredients().getFirst().amount() == 50
                        && recipe.fluidIngredients().getFirst().ingredient().test(new FluidStack(ModFluids.WOOD_TAR.get(), 1)),
                "The fluid ingredient should be kept");
        helper.assertTrue(recipe.fluidResults().size() == 1 && recipe.fluidResults().getFirst().is(ModFluids.WOOD_TAR.get())
                && recipe.fluidResults().getFirst().getAmount() == 250, "The fluid result should be kept");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void machineRecipeWithoutFluidsKeepsItsJsonFree(GameTestHelper helper) {
        MachineRecipe recipe = roundTrip(helper, """
                {"type": "arffornia:machine", "machine": "arffornia:smelter",
                 "ingredients": [{"ingredient": {"item": "minecraft:stick"}, "count": 1}],
                 "results": [{"id": "minecraft:stone", "count": 1}]}
                """);
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        JsonObject encoded = MachineRecipe.CODEC.codec().encodeStart(ops, recipe).getOrThrow().getAsJsonObject();

        helper.assertTrue(recipe.fluidIngredients().isEmpty() && recipe.fluidResults().isEmpty(), "No fluids expected");
        helper.assertFalse(encoded.has("fluid_ingredients") || encoded.has("fluid_results"), "An item-only recipe writes no fluid fields: " + encoded);
        helper.succeed();
    }

    /** Decodes {@code json}, checks the codec and the network form give the same recipe back, and returns it. */
    private static MachineRecipe roundTrip(GameTestHelper helper, String json) {
        var registries = helper.getLevel().registryAccess();
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        MachineRecipe recipe = (MachineRecipe) Recipe.CODEC.parse(ops, JsonParser.parseString(json)).getOrThrow();
        var encoded = MachineRecipe.CODEC.codec().encodeStart(ops, recipe).getOrThrow();
        MachineRecipe reparsed = MachineRecipe.CODEC.codec().parse(ops, encoded).getOrThrow();

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        MachineRecipe.STREAM_CODEC.encode(buf, recipe);
        MachineRecipe synced = MachineRecipe.STREAM_CODEC.decode(buf);
        // The network form resolves item tags, so compare everything but the item ingredients through the codec.
        MachineRecipe syncedWithOwnIngredients = new MachineRecipe(synced.machine(), synced.stage(), recipe.ingredients(),
                synced.fluidIngredients(), synced.results(), synced.fluidResults(), synced.energy(), synced.time());
        var after = MachineRecipe.CODEC.codec().encodeStart(ops, syncedWithOwnIngredients).getOrThrow();
        var afterJson = MachineRecipe.CODEC.codec().encodeStart(ops, reparsed).getOrThrow();

        helper.assertTrue(encoded.equals(afterJson), "JSON round trip changed the recipe: " + encoded + " vs " + afterJson);
        helper.assertTrue(encoded.equals(after), "Network round trip changed the recipe: " + encoded + " vs " + after);
        return recipe;
    }

    // ---- Smelter formation -----------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void smelterFormsWithoutAFluidOutputPort(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);

        helper.assertTrue(capability(helper, Capabilities.FluidHandler.BLOCK, smelter(OTHER_MIDDLE_BRICK)) == null, "A brick carries no fluid");
        helper.assertTrue(machine.fluidTank().getCapacity() == 0, "Without a fluid output port the Smelter has no tank");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterFormsWithAFluidOutputPortInPlaceOfAMiddleBrick(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), true);

        IFluidHandler port = capability(helper, Capabilities.FluidHandler.BLOCK, smelter(MIDDLE_BRICK));
        helper.assertTrue(port != null && port.getTanks() == 1 && port.getTankCapacity(0) == 4_000, "The port should reach a 4,000 mB tank");
        helper.assertTrue(port.fill(new FluidStack(ModFluids.WOOD_TAR.get(), 100), IFluidHandler.FluidAction.SIMULATE) == 0,
                "An output port must not take fluid in");
        helper.assertTrue(machine.fluidTank().getCapacity() == 4_000, "The Smelter keeps 4,000 mB");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterTakesOnlyOneFluidOutputPort(GameTestHelper helper) {
        buildSmelter(helper, ModBlocks.FIREBOX.get());
        helper.setBlock(smelter(MIDDLE_BRICK), ModBlocks.FLUID_OUTPUT_PORT.get());
        helper.setBlock(smelter(OTHER_MIDDLE_BRICK), ModBlocks.FLUID_OUTPUT_PORT.get());

        Multiblocks.Result result = wrench(helper, player(helper), smelter(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "Two fluid output ports must not form, got " + result);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void fluidOutputPortBelongsInTheMiddleLayer(GameTestHelper helper) {
        buildSmelter(helper, ModBlocks.FIREBOX.get());
        helper.setBlock(smelter(TOP_BRICK), ModBlocks.FLUID_OUTPUT_PORT.get());

        Multiblocks.Result result = wrench(helper, player(helper), smelter(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "A port in the roof must not form, got " + result);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterFormsWithAFireboxInItsHatch(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);

        helper.assertTrue(machine.fireboxes() == 1, "One firebox expected, got " + machine.fireboxes());
        helper.assertTrue(capability(helper, Capabilities.EnergyStorage.BLOCK, smelter(HATCH)) == null, "A firebox takes no FE");
        IItemHandler fuel = capability(helper, Capabilities.ItemHandler.BLOCK, smelter(HATCH));
        helper.assertTrue(fuel != null && fuel.insertItem(0, new ItemStack(Items.COAL), true).isEmpty(), "The firebox should take coal");
        helper.assertFalse(fuel.insertItem(0, new ItemStack(Items.IRON_INGOT), true).isEmpty(), "The firebox takes fuel only");
        helper.succeed();
    }

    // ---- recipes ---------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void woodTarFillsThePortOnAFireboxWithNoEnergyAnywhere(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), true);
        insert(helper, smelter(HATCH), new ItemStack(Items.COAL));
        insert(helper, smelter(INPUT_PORT), new ItemStack(Items.OAK_LOG, 4));

        helper.succeedWhen(() -> {
            helper.assertTrue(machine.energy().getEnergyStored() == 0, "No FE may be involved");
            helper.assertTrue(output(machine).is(Items.CHARCOAL), "Charcoal expected, got " + output(machine) + " (" + machine.status() + ")");
            IFluidHandler port = capability(helper, Capabilities.FluidHandler.BLOCK, smelter(MIDDLE_BRICK));
            FluidStack tar = port.drain(1_000, IFluidHandler.FluidAction.SIMULATE);
            helper.assertTrue(tar.is(ModFluids.WOOD_TAR.get()) && tar.getAmount() == 250, "250 mB of wood tar expected, got " + tar);
            helper.assertTrue(machine.fuel().getStackInSlot(0).isEmpty(), "The coal should be burning");
            helper.assertTrue(machine.burnLeft() == 1_600 - CRAFT_TICKS, "One craft burns 200 of the coal's 1,600 ticks, left " + machine.burnLeft());
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void woodTarWaitsForAFluidOutputPort(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = poweredSmelter(helper);
        insert(helper, smelter(INPUT_PORT), new ItemStack(Items.BIRCH_LOG, 4));

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(machine.status() == MachineStatus.NO_FLUID_PORT, "Expected NO_FLUID_PORT, got " + machine.status());
            helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 4 && output(machine).isEmpty(), "Nothing may be used or made");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void fluidOutputPortFillsABucketByHand(GameTestHelper helper) {
        FakePlayer player = player(helper);
        MultiblockMachineBlockEntity machine = formedSmelter(helper, player, ModBlocks.FIREBOX.get(), true);
        machine.fluidTank().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 1_000), IFluidHandler.FluidAction.EXECUTE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        BlockPos port = helper.absolutePos(smelter(MIDDLE_BRICK));
        BlockState state = helper.getLevel().getBlockState(port);

        state.useItemOn(player.getMainHandItem(), helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(port), Direction.UP, port, false));

        helper.assertTrue(player.getMainHandItem().is(ModItems.WOOD_TAR_BUCKET.get()), "The bucket should fill with tar, got " + player.getMainHandItem());
        helper.assertTrue(machine.fluidTank().isEmpty(), "The tank should be empty");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void fireboxRefusesFuelThatLeavesAnItemBehind(GameTestHelper helper) {
        formedSmelter(helper, ModBlocks.FIREBOX.get(), false);
        IItemHandler fuel = capability(helper, Capabilities.ItemHandler.BLOCK, smelter(HATCH));

        ItemStack rest = fuel.insertItem(0, new ItemStack(Items.LAVA_BUCKET), false);

        helper.assertTrue(rest.is(Items.LAVA_BUCKET), "A lava bucket would leave an empty bucket stuck in the slot");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void fireboxFuelCannotBePulledOut(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);
        insert(helper, smelter(HATCH), new ItemStack(Items.COAL, 3));
        IItemHandler fuel = capability(helper, Capabilities.ItemHandler.BLOCK, smelter(HATCH));

        ItemStack pulled = fuel.extractItem(0, 64, false);

        helper.assertTrue(pulled.isEmpty() && machine.fuel().getStackInSlot(0).getCount() == 3, "A firebox is input only, pulled " + pulled);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS + 100)
    public static void woodTarWaitsWhileTheTankIsFull(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), true);
        machine.energy().setEnergy(machine.energy().getMaxEnergyStored());
        machine.fluidTank().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 4_000), IFluidHandler.FluidAction.EXECUTE);
        insert(helper, smelter(INPUT_PORT), new ItemStack(Items.OAK_LOG, 4));

        helper.runAfterDelay(CRAFT_TICKS + 40, () -> {
            helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 4 && output(machine).isEmpty(), "Nothing may be used or made, status " + machine.status());
            helper.assertTrue(machine.fluidTank().getFluidAmount() == 4_000, "The tank must stay full");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void smelterSavedWithTwoInputsKeepsItsOutputsInOutputSlots(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);
        var registries = helper.getLevel().registryAccess();
        CompoundTag tag = machine.saveWithoutMetadata(registries);
        ItemStackHandler before = new ItemStackHandler(4);
        before.setStackInSlot(0, new ItemStack(Items.RAW_IRON, 5));
        before.setStackInSlot(1, new ItemStack(Items.CHARCOAL, 2));
        before.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 7));
        before.setStackInSlot(3, new ItemStack(Items.GOLD_INGOT, 1));
        tag.put("inventory", before.serializeNBT(registries));
        tag.remove("inputs");

        SmelterBlockEntity loaded = new SmelterBlockEntity(machine.getBlockPos(), machine.getBlockState());
        loaded.loadWithComponents(tag, registries);

        var layout = loaded.type().layout();
        helper.assertTrue(loaded.items().getStackInSlot(0).is(Items.RAW_IRON) && loaded.items().getStackInSlot(1).is(Items.CHARCOAL),
                "Old inputs stay in the first input slots");
        helper.assertTrue(loaded.items().getStackInSlot(2).isEmpty(), "The new third input must start empty, got " + loaded.items().getStackInSlot(2));
        helper.assertTrue(loaded.items().getStackInSlot(layout.outputSlot(0)).getCount() == 7
                && loaded.items().getStackInSlot(layout.outputSlot(1)).is(Items.GOLD_INGOT), "Old outputs move to the output slots");
        helper.succeed();
    }

    private static CompoundTag withBurnLeft(MultiblockMachineBlockEntity machine, GameTestHelper helper, int burnLeft) {
        CompoundTag tag = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        tag.putInt("burnLeft", burnLeft);
        return tag;
    }

    @GameTest(template = PLATFORM)
    public static void fireboxFuelAndTarSurviveSaveAndLoad(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), true);
        insert(helper, smelter(HATCH), new ItemStack(Items.COAL, 5));
        machine.loadWithComponents(withBurnLeft(machine, helper, 321), helper.getLevel().registryAccess());
        machine.fluidTank().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 750), IFluidHandler.FluidAction.EXECUTE);
        var registries = helper.getLevel().registryAccess();

        SmelterBlockEntity loaded = new SmelterBlockEntity(machine.getBlockPos(), machine.getBlockState());
        loaded.loadWithComponents(machine.saveWithoutMetadata(registries), registries);

        helper.assertTrue(loaded.fireboxes() == 1 && loaded.fuel().getStackInSlot(0).getCount() == 5, "Fireboxes and fuel should round-trip");
        helper.assertTrue(loaded.burnLeft() == 321, "The fire should round-trip, got " + loaded.burnLeft());
        helper.assertTrue(loaded.fluidTank().getCapacity() == 4_000 && loaded.fluidTank().getFluidAmount() == 750, "The tar tank should round-trip");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterSubstitutesReachTheClient(GameTestHelper helper) {
        ClientboundMultiblocksPacket packet = ClientboundMultiblocksPacket.of(MultiblockDefinitions.server());
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);

        ClientboundMultiblocksPacket.STREAM_CODEC.encode(buf, packet);
        ClientboundMultiblocksPacket decoded = ClientboundMultiblocksPacket.STREAM_CODEC.decode(buf);

        ResourceLocation smelter = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter");
        var sent = packet.entries().stream().filter(entry -> entry.id().equals(smelter)).findFirst().orElseThrow();
        var received = decoded.entries().stream().filter(entry -> entry.id().equals(smelter)).findFirst().orElseThrow();
        helper.assertTrue(!sent.substitutes().isEmpty() && received.substitutes().equals(sent.substitutes()),
                "The Smelter's hatch and fluid port substitutes should reach the client, got " + received.substitutes());
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void fireboxWithoutFuelLeavesTheSmelterWithoutEnergy(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, ModBlocks.FIREBOX.get(), false);
        insert(helper, smelter(INPUT_PORT), new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL));

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.NO_ENERGY, "Expected NO_ENERGY, got " + machine.status());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void fireboxFuelledByHandRunsTheSmelter(GameTestHelper helper) {
        FakePlayer player = player(helper);
        MultiblockMachineBlockEntity machine = formedSmelter(helper, player, ModBlocks.FIREBOX.get(), false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 3));
        BlockPos firebox = helper.absolutePos(smelter(HATCH));
        helper.getLevel().getBlockState(firebox).useItemOn(player.getMainHandItem(), helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(firebox), Direction.SOUTH, firebox, false));
        helper.assertTrue(player.getMainHandItem().isEmpty() && machine.fuel().getStackInSlot(0).getCount() == 3, "The coal should go in the firebox");
        insert(helper, smelter(INPUT_PORT), new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL));

        helper.succeedWhen(() -> helper.assertTrue(output(machine).is(ModItems.BLISTER_STEEL_INGOT.get()),
                "Blister steel expected, got " + output(machine) + " (" + machine.status() + ")"));
    }

    private static void useOn(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(smelter(relative));
        helper.getLevel().getBlockState(pos).useItemOn(player.getMainHandItem(), helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotFuelTheFirebox(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, player(helper), ModBlocks.FIREBOX.get(), false);
        FakePlayer stranger = stranger(helper);

        useOn(helper, stranger, HATCH, new ItemStack(Items.COAL, 3));

        helper.assertTrue(machine.fuel().getStackInSlot(0).isEmpty() && stranger.getMainHandItem().getCount() == 3,
                "Another team's coal must not go in the firebox");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotFillABucketAtTheFluidPort(GameTestHelper helper) {
        MultiblockMachineBlockEntity machine = formedSmelter(helper, player(helper), ModBlocks.FIREBOX.get(), true);
        machine.fluidTank().fill(new FluidStack(ModFluids.WOOD_TAR.get(), 1_000), IFluidHandler.FluidAction.EXECUTE);
        FakePlayer stranger = stranger(helper);

        useOn(helper, stranger, MIDDLE_BRICK, new ItemStack(Items.BUCKET));

        helper.assertTrue(machine.fluidTank().getFluidAmount() == 1_000 && stranger.getMainHandItem().is(Items.BUCKET),
                "Another team must not take the tar");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void smelterMakesBlisterSteelFromIronAndCharcoal(GameTestHelper helper) {
        runsOnPoweredSmelter(helper, new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2),
                new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.CHARCOAL));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void smelterMakesCrucibleSteelFromBlisterSteelAndClay(GameTestHelper helper) {
        runsOnPoweredSmelter(helper, new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 2),
                new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void cokeGivesThreeCrucibleSteelIngotsInsteadOfTwo(GameTestHelper helper) {
        runsOnPoweredSmelter(helper, new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3),
                new ItemStack(ModItems.BLISTER_STEEL_INGOT.get(), 2), new ItemStack(Items.CLAY_BALL),
                new ItemStack(fromTag(helper, "c:coal_coke")));
    }

    @GameTest(template = PLATFORM, timeoutTicks = CRAFT_TICKS * 2)
    public static void smelterMakesGalenaFromLeadAndGunpowder(GameTestHelper helper) {
        runsOnPoweredSmelter(helper, new ItemStack(ModItems.GALENA_CRYSTAL.get(), 1),
                new ItemStack(fromTag(helper, "c:ingots/lead")), new ItemStack(Items.GUNPOWDER));
    }

    // ---- Alloy Furnace ---------------------------------------------------------------------------------------------

    private static final BlockPos CRUCIBLE = new BlockPos(6, 2, 6);

    /** The three kilns of {@code AlloyFurnaceGameTests}: west, east and south of the crucible, one channel each. */
    private record Kiln(BlockPos channel, BlockPos centre, Rotation rotation) {
    }

    private static final List<Kiln> THREE_KILNS = List.of(
            new Kiln(new BlockPos(5, 2, 6), new BlockPos(3, 2, 6), Rotation.CLOCKWISE_90),
            new Kiln(new BlockPos(7, 2, 6), new BlockPos(9, 2, 6), Rotation.COUNTERCLOCKWISE_90),
            new Kiln(new BlockPos(6, 2, 7), new BlockPos(6, 2, 9), Rotation.NONE));

    @GameTest(template = PLATFORM_WIDE, timeoutTicks = CRAFT_TICKS * 2)
    public static void threeKilnAlloyFurnaceMakesGunmetalOnFireboxesOnly(GameTestHelper helper) {
        helper.setBlock(CRUCIBLE, ModBlocks.ALLOY_CRUCIBLE.get());
        for (Kiln kiln : THREE_KILNS) {
            helper.setBlock(kiln.channel(), ModBlocks.MOLTEN_CHANNEL.get());
            buildKiln(helper, kiln.centre(), kiln.rotation(), ModBlocks.FIREBOX.get());
        }
        Multiblocks.Result result = wrench(helper, player(helper), CRUCIBLE);
        helper.assertTrue(result == Multiblocks.Result.FORMED, "The Alloy Furnace should form with fireboxes, got " + result);
        AlloyFurnaceBlockEntity furnace = (AlloyFurnaceBlockEntity) helper.getBlockEntity(CRUCIBLE);
        helper.assertTrue(furnace.fireboxes() == 3, "Three fireboxes expected, got " + furnace.fireboxes());
        Kiln first = THREE_KILNS.getFirst();
        insert(helper, at(first.centre(), first.rotation(), KILN_DRIVE), new ItemStack(Items.COAL));
        insert(helper, at(first.centre(), first.rotation(), KILN_INPUT_PORT), new ItemStack(Items.COPPER_INGOT, 6),
                new ItemStack(fromTag(helper, "c:ingots/tin")), new ItemStack(fromTag(helper, "c:ingots/zinc")));

        helper.succeedWhen(() -> {
            helper.assertTrue(furnace.energy().getEnergyStored() == 0, "No FE may be involved");
            ItemStack made = furnace.items().getStackInSlot(MachineTypes.ALLOY_FURNACE.layout().outputSlot(0));
            helper.assertTrue(made.is(ModItems.GUNMETAL_INGOT.get()) && made.getCount() == 8,
                    "8 gunmetal expected, got " + made + " (" + furnace.status() + ")");
        });
    }

    // ---- recipe dump -----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void recipeDumpListsTheMaterialRecipesWithTheirFluids(GameTestHelper helper) {
        try {
            Path dir = Files.createTempDirectory("arffornia-materials-dump");
            RecipeGraphDump.write(helper.getLevel().getServer(), dir);
            Map<String, JsonObject> rows = Files.readAllLines(dir.resolve("recipes.jsonl")).stream()
                    .map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .collect(Collectors.toMap(row -> row.get("id").getAsString(), Function.identity(), (a, b) -> a));

            for (String id : List.of("smelter/wood_tar", "smelter/blister_steel", "smelter/crucible_steel", "smelter/crucible_steel_coke",
                    "smelter/galena_crystal", "alloy_furnace/gunmetal")) {
                helper.assertTrue(rows.containsKey("arffornia:" + id), "The dump should list arffornia:" + id);
            }
            JsonObject tar = rows.get("arffornia:smelter/wood_tar").getAsJsonObject("json");
            helper.assertTrue(tar.has("fluid_results") && tar.getAsJsonArray("fluid_results").get(0).getAsJsonObject()
                    .get("fluid").getAsString().equals("arffornia:wood_tar"), "The wood tar row should carry its fluid: " + tar);
            helper.succeed();
        } catch (IOException e) {
            helper.fail("dump failed: " + e.getMessage());
        }
    }
}
