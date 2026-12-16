package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineBlock;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.machine.smelter.SmelterBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MachinePorts;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.Multiblocks;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.network.ServerboundTogglePortPacket;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Smelter multiblock end to end: formation with the Wrench in every orientation, disassembly, ports, recipe
 * processing against the machine's own progression. Ids start far from {@link ArfforniaGameTests}' so both suites can
 * share the in-memory backend.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SmelterGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos CENTRE = new BlockPos(2, 2, 2);

    /** The Smelter template, relative to its centre block: layers bottom to top, rows front (north) to back, west to east. */
    private static final String[][] LAYERS = {
            {"CHC", "OCC", "CCC"},
            {"BKB", "B#B", "BBB"},
            {"BBB", "BIB", "BBB"},
    };
    private static final BlockPos CONTROLLER = new BlockPos(0, 0, -1);
    /** In the middle of the top, under the model's crown hopper. */
    private static final BlockPos INPUT_PORT = new BlockPos(0, 1, 0);
    /** Low on the tap and mould side. */
    private static final BlockPos OUTPUT_PORT = new BlockPos(-1, -1, 0);
    /** The fuel hatch, under the fire window. */
    private static final BlockPos FIREBOX = new BlockPos(0, -1, -1);
    private static final BlockPos BRICK = new BlockPos(1, 1, 1);
    private static final BlockPos CASING = new BlockPos(0, -1, 0);

    private SmelterGameTests() {
    }

    private record Built(Map<BlockPos, BlockState> blocks, Rotation rotation, Mirror mirror) {
        BlockPos at(BlockPos relativeToCentre) {
            return CENTRE.offset(StructureTemplate.transform(relativeToCentre, mirror, rotation, BlockPos.ZERO));
        }
    }

    private static BlockState stateOf(char key) {
        return switch (key) {
            case 'C' -> ModBlocks.MACHINE_CASING.get().defaultBlockState();
            case 'B' -> Blocks.BRICKS.defaultBlockState();
            case '#' -> Blocks.MAGMA_BLOCK.defaultBlockState();
            case 'K' -> ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState();
            case 'I' -> ModBlocks.ITEM_INPUT_PORT.get().defaultBlockState();
            case 'O' -> ModBlocks.ITEM_OUTPUT_PORT.get().defaultBlockState();
            case 'H' -> ModBlocks.FIREBOX.get().defaultBlockState();
            default -> throw new IllegalArgumentException("unknown key " + key);
        };
    }

    /** Builds the Smelter around {@link #CENTRE}, turned and mirrored, as a player would; returns relative positions. */
    private static Built build(GameTestHelper helper, Rotation rotation, Mirror mirror) {
        Built built = new Built(new HashMap<>(), rotation, mirror);
        for (int y = 0; y < LAYERS.length; y++) {
            for (int z = 0; z < LAYERS[y].length; z++) {
                for (int x = 0; x < LAYERS[y][z].length(); x++) {
                    BlockPos pos = built.at(new BlockPos(x - 1, y - 1, z - 1));
                    BlockState state = stateOf(LAYERS[y][z].charAt(x));
                    helper.setBlock(pos, state);
                    built.blocks().put(pos, state);
                }
            }
        }
        return built;
    }

    private static FakePlayer player(GameTestHelper helper, int id) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "smelter" + id));
        Vec3 pos = helper.absoluteVec(new Vec3(2.5, 1, 0.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        return player;
    }

    /** A player whose active progression {@code id} the server knows, with these milestones completed. */
    private static FakePlayer playerOnProgression(GameTestHelper helper, int id, Integer... completed) {
        ProgressionBackends.fake().createProgression(id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(completed), null, false));
        FakePlayer player = player(helper, id);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        return player;
    }

    private static Multiblocks.Result wrench(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        return Multiblocks.tryForm(helper.getLevel(), helper.absolutePos(relative), player).orElseThrow();
    }

    private static MultiblockMachineBlockEntity formed(GameTestHelper helper, int id, Integer... completed) {
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id, completed);
        Multiblocks.Result result = wrench(helper, player, built.at(CONTROLLER));
        helper.assertTrue(result == Multiblocks.Result.FORMED, "Smelter should form, got " + result);
        return (MultiblockMachineBlockEntity) helper.getBlockEntity(built.at(CONTROLLER));
    }

    private static void unlock(GameTestHelper helper, long progressionId, int milestoneId) {
        MinecraftServer server = helper.getLevel().getServer();
        ProgressionSnapshot current = Progressions.find(server, progressionId).orElseThrow();
        Set<Integer> completed = new HashSet<>(current.completedMilestones());
        completed.add(milestoneId);
        Progressions.store(server, new ProgressionSnapshot(progressionId, completed, current.currentMilestoneId(), current.retired()));
    }

    private static void registerRecipe(GameTestHelper helper, int id, MachineRecipe recipe) {
        ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/smelter_" + id);
        RecipeManager manager = helper.getLevel().getServer().getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(recipeId));
        recipes.add(new RecipeHolder<>(recipeId, recipe));
        manager.replaceRecipes(recipes);
    }

    /** Raw iron + coal into iron ingots, behind milestone {@code id}; ingredients unique to the test so recipes do not collide. */
    private static MachineRecipe ironRecipe(int id, Item input) {
        return ironRecipe(Stages.milestoneStage(id), input);
    }

    private static MachineRecipe ironRecipe(String gate, Item input) {
        return new MachineRecipe(MachineTypes.SMELTER.id(), Optional.of(gate),
                List.of(SizedIngredient.of(input, 2)), List.of(new ItemStack(Items.IRON_INGOT, 1)), 100, 10);
    }

    private static <T> T capability(GameTestHelper helper, BlockCapability<T, Direction> capability,
                                    BlockPos relative, Direction side) {
        return helper.getLevel().getCapability(capability, helper.absolutePos(relative), side);
    }

    private static void assertBlocksRestored(GameTestHelper helper, Built built, BlockPos except) {
        built.blocks().forEach((pos, state) -> {
            if (!pos.equals(except)) {
                helper.assertBlockPresent(state.getBlock(), pos);
            }
        });
    }

    // ---- formation ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void wrenchFormsACompleteSmelter(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        BlockPos controller = helper.absolutePos(built.at(CONTROLLER));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));

        InteractionResult result = ModItems.WRENCH.get().onItemUseFirst(player.getMainHandItem(), new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(controller), Direction.NORTH, controller, false)));

        helper.assertTrue(result.consumesAction(), "The Wrench should act on the controller");
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) helper.getBlockEntity(built.at(CONTROLLER));
        helper.assertTrue(machine.linkedProgressionId() == id, "The Smelter should belong to the former's progression");
        helper.assertTrue(machine.getBlockState().getValue(MachineBlock.FACING) == Direction.NORTH, "The Smelter should face north");
        helper.assertTrue(machine.parts().size() == 26, "26 parts expected, got " + machine.parts().size());
        helper.assertBlockPresent(ModBlocks.MULTIBLOCK_PART.get(), built.at(BRICK));
        MultiblockPartBlockEntity brick = (MultiblockPartBlockEntity) helper.getBlockEntity(built.at(BRICK));
        helper.assertTrue(brick.original().is(Blocks.BRICKS), "A part should remember the block it replaced");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterFormsWhenRotated(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.CLOCKWISE_90, Mirror.NONE);

        Multiblocks.Result result = wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.FORMED, "A rotated Smelter should form, got " + result);
        Direction facing = helper.getBlockState(built.at(CONTROLLER)).getValue(MachineBlock.FACING);
        helper.assertTrue(facing == Direction.EAST, "A Smelter turned clockwise should face east, got " + facing);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterFormsWhenMirroredAndKeepsItsPortsApart(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.COUNTERCLOCKWISE_90, Mirror.FRONT_BACK);

        Multiblocks.Result result = wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.FORMED, "A mirrored Smelter should form, got " + result);
        IItemHandler input = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(INPUT_PORT), Direction.UP);
        helper.assertTrue(input != null && input.insertItem(0, new ItemStack(Items.RAW_IRON), true).isEmpty(),
                "The mirrored input port should still accept items");
        IItemHandler output = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(OUTPUT_PORT), Direction.UP);
        helper.assertTrue(output != null && !output.insertItem(0, new ItemStack(Items.RAW_IRON), true).isEmpty(),
                "The mirrored output port must not accept items");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void incompleteSmelterDoesNotForm(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        helper.setBlock(built.at(BRICK), Blocks.AIR);
        helper.setBlock(built.at(CASING), Blocks.STONE);

        Multiblocks.Result result = wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "A Smelter with a gap and a wrong block must not form, got " + result);
        helper.assertBlockPresent(ModBlocks.SMELTER_CONTROLLER.get(), built.at(CONTROLLER));
        helper.assertBlockPresent(ModBlocks.MACHINE_CASING.get(), built.at(new BlockPos(1, -1, 1)));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void formationNeedsTheStageOfTheDefinition(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        MultiblockDefinition smelter = MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.SMELTER_CONTROLLER.get()).orElseThrow();
        MultiblockDefinition gated = new MultiblockDefinition(smelter.id(), smelter.shape(), smelter.trigger(), smelter.master(),
                Optional.of(Stages.milestoneStage(id)));
        BlockPos controller = helper.absolutePos(built.at(CONTROLLER));

        Multiblocks.Result locked = Multiblocks.tryForm(helper.getLevel(), controller, player, gated);
        unlock(helper, id, id);
        Multiblocks.Result unlocked = Multiblocks.tryForm(helper.getLevel(), controller, player, gated);

        helper.assertTrue(locked == Multiblocks.Result.LOCKED, "Formation must wait for the milestone, got " + locked);
        helper.assertTrue(unlocked == Multiblocks.Result.FORMED, "Formation should succeed once unlocked, got " + unlocked);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void machineOfTheNextStageDoesNotFormAtTheCurrentStage(GameTestHelper helper) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        Progressions.store(server, Progressions.find(server, id).orElseThrow().withOpenStage(2));
        MultiblockDefinition smelter = MultiblockDefinitions.forTrigger(helper.getLevel(), ModBlocks.SMELTER_CONTROLLER.get()).orElseThrow();
        MultiblockDefinition stageThree = new MultiblockDefinition(smelter.id(), smelter.shape(), smelter.trigger(), smelter.master(),
                Optional.of(Stages.stage(3)));
        BlockPos controller = helper.absolutePos(built.at(CONTROLLER));

        Multiblocks.Result atStageTwo = Multiblocks.tryForm(helper.getLevel(), controller, player, stageThree);
        Progressions.store(server, Progressions.find(server, id).orElseThrow().withOpenStage(3));
        Multiblocks.Result atStageThree = Multiblocks.tryForm(helper.getLevel(), controller, player, stageThree);

        helper.assertTrue(atStageTwo == Multiblocks.Result.LOCKED, "A stage 3 machine must not form at stage 2, got " + atStageTwo);
        helper.assertTrue(atStageThree == Multiblocks.Result.FORMED, "It forms once stage 3 is open, got " + atStageThree);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void formationIsRefusedWithoutAProgression(GameTestHelper helper) {
        Built built = build(helper, Rotation.NONE, Mirror.NONE);

        Multiblocks.Result result = wrench(helper, player(helper, GameTestIds.next()), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.NO_PROGRESSION, "Formation must be refused, got " + result);
        helper.assertBlockPresent(ModBlocks.SMELTER_CONTROLLER.get(), built.at(CONTROLLER));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void formationIsRefusedForARetiredProgression(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, true));

        Multiblocks.Result result = wrench(helper, player, built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.NOT_SERVING, "Formation must be refused, got " + result);
        helper.succeed();
    }

    // ---- disassembly ---------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void breakingAPartRestoresEveryOtherBlock(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.CLOCKWISE_180, Mirror.NONE);
        wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.destroyBlock(built.at(BRICK));

        helper.assertBlockPresent(Blocks.AIR, built.at(BRICK));
        assertBlocksRestored(helper, built, built.at(BRICK));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void breakingTheMasterRestoresEveryOtherBlockAndDropsItsContents(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) helper.getBlockEntity(built.at(CONTROLLER));
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_GOLD, 5));

        helper.destroyBlock(built.at(CONTROLLER));

        assertBlocksRestored(helper, built, built.at(CONTROLLER));
        helper.assertItemEntityPresent(Items.RAW_GOLD, built.at(CONTROLLER), 2.0);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void minedPartDropsItsOriginalBlockWithTheRightTool(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        wrench(helper, player, built.at(CONTROLLER));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));

        player.gameMode.destroyBlock(helper.absolutePos(built.at(BRICK)));

        helper.assertItemEntityPresent(Items.BRICKS, built.at(BRICK), 2.0);
        assertBlocksRestored(helper, built, built.at(BRICK));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void minedPartDropsNothingByHandWhenItsOriginalNeedsAPickaxe(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        FakePlayer player = playerOnProgression(helper, id);
        wrench(helper, player, built.at(CONTROLLER));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        player.gameMode.destroyBlock(helper.absolutePos(built.at(BRICK)));

        helper.assertItemEntityNotPresent(Items.BRICKS, built.at(BRICK), 2.0);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void partBrokenWithoutAPlayerStillDropsItsOriginalBlock(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.getLevel().destroyBlock(helper.absolutePos(built.at(BRICK)), true);

        helper.assertItemEntityPresent(Items.BRICKS, built.at(BRICK), 2.0);
        helper.succeed();
    }

    // ---- ports ---------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void portsProxyTheMachine(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        Built built = new Built(Map.of(), Rotation.NONE, Mirror.NONE);
        machine.items().setStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0), new ItemStack(Items.IRON_INGOT, 3));

        IItemHandler input = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(INPUT_PORT), Direction.EAST);
        ItemStack rest = input.insertItem(0, new ItemStack(Items.RAW_IRON, 4), false);
        IItemHandler output = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(OUTPUT_PORT), Direction.WEST);
        ItemStack extracted = output.extractItem(0, 64, false);
        IItemHandler hatch = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(FIREBOX), Direction.NORTH);
        ItemStack fuelRest = hatch.insertItem(0, new ItemStack(Items.COAL, 2), false);

        helper.assertTrue(rest.isEmpty() && machine.items().getStackInSlot(0).is(Items.RAW_IRON), "The input port should fill the machine");
        helper.assertTrue(input.extractItem(0, 1, true).isEmpty(), "The input port must not give items back");
        helper.assertTrue(extracted.is(Items.IRON_INGOT) && extracted.getCount() == 3, "The output port should drain the machine");
        helper.assertTrue(fuelRest.isEmpty() && machine.fuel().getStackInSlot(0).is(Items.COAL), "The hatch should take the fuel");
        for (BlockPos pos : machine.parts()) {
            helper.assertTrue(helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP) == null,
                    "The coal-fired Smelter takes no FE, yet " + pos + " does");
        }
        helper.assertTrue(capability(helper, Capabilities.ItemHandler.BLOCK, built.at(BRICK), Direction.UP) == null, "A brick is not a port");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void wrenchSwitchesAPortFaceOffAndItStaysOffAfterReload(GameTestHelper helper) {
        int id = GameTestIds.next();
        formed(helper, id);
        Built built = new Built(Map.of(), Rotation.NONE, Mirror.NONE);
        MultiblockPartBlockEntity port = (MultiblockPartBlockEntity) helper.getBlockEntity(built.at(INPUT_PORT));

        Optional<SideMode> mode = port.cycleSide(Direction.EAST);
        var registries = helper.getLevel().registryAccess();
        MultiblockPartBlockEntity reloaded = new MultiblockPartBlockEntity(port.getBlockPos(), port.getBlockState());
        reloaded.loadWithComponents(port.saveWithoutMetadata(registries), registries);

        helper.assertTrue(mode.equals(Optional.of(SideMode.NONE)), "An input face should switch off, got " + mode);
        helper.assertTrue(capability(helper, Capabilities.ItemHandler.BLOCK, built.at(INPUT_PORT), Direction.EAST) == null, "The switched-off face must expose nothing");
        helper.assertTrue(capability(helper, Capabilities.ItemHandler.BLOCK, built.at(INPUT_PORT), Direction.UP) != null, "Other faces stay open");
        helper.assertTrue(reloaded.side(Direction.EAST) == SideMode.NONE, "The face mode should be saved");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pipeCapabilityCachedBeforeFormationSeesThePort(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        BlockCapabilityCache<IItemHandler, Direction> cache = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK,
                helper.getLevel(), helper.absolutePos(built.at(INPUT_PORT)), Direction.EAST);
        helper.assertTrue(cache.getCapability() == null, "An unformed port exposes nothing");

        wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        IItemHandler port = cache.getCapability();
        helper.assertTrue(port != null && port.insertItem(0, new ItemStack(Items.RAW_IRON), true).isEmpty(),
                "A pipe's cached capability should see the formed input port");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void onlyThePlayersOfItsProgressionMaySwitchAPort(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        BlockPos port = helper.absolutePos(new Built(Map.of(), Rotation.NONE, Mirror.NONE).at(INPUT_PORT));
        FakePlayer stranger = playerOnProgression(helper, GameTestIds.next());
        FakePlayer owner = playerOnProgression(helper, id);
        UseOnContext onEastFace = new UseOnContext(stranger, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(port), Direction.EAST, port, false));

        ModItems.WRENCH.get().onItemUseFirst(new ItemStack(ModItems.WRENCH.get()), onEastFace);
        SideMode afterStranger = ((MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(port)).side(Direction.EAST);
        ModItems.WRENCH.get().onItemUseFirst(new ItemStack(ModItems.WRENCH.get()), new UseOnContext(owner, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(port), Direction.EAST, port, false)));
        SideMode afterOwner = ((MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(port)).side(Direction.EAST);

        helper.assertTrue(machine.linkedProgressionId() == id, "The Smelter belongs to progression " + id);
        helper.assertTrue(afterStranger == SideMode.INPUT, "Another progression must not switch the port");
        helper.assertTrue(afterOwner == SideMode.NONE, "The owner's Wrench should switch the face off");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void smelterWaitsWhenItsOutputIsFull(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.RAW_COPPER_BLOCK));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        machine.items().setStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0), new ItemStack(Items.DIRT, 64));
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_COPPER_BLOCK, 4));
        machine.energy().receiveEnergy(10_000, false);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.OUTPUT_FULL, "Status should be OUTPUT_FULL, got " + machine.status());
            helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed");
            helper.succeed();
        });
    }

    // ---- processing ----------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void smelterWaitsForItsStageThenSmelts(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.RAW_IRON));
        MultiblockMachineBlockEntity machine = formed(helper, id);
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_IRON, 4));
        machine.energy().receiveEnergy(10_000, false);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.items().getStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0)).isEmpty(), "A locked recipe must not run");
            helper.assertTrue(machine.status() == MachineStatus.LOCKED, "Status should be LOCKED, got " + machine.status());
            unlock(helper, id, id);
            helper.succeedWhen(() -> {
                ItemStack out = machine.items().getStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0));
                helper.assertTrue(out.is(Items.IRON_INGOT), "The Smelter should smelt once its progression has the stage");
                helper.assertTrue(machine.energy().getEnergyStored() <= 10_000 - 100, "A craft should cost its energy, left " + machine.energy().getEnergyStored());
            });
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void smelterWaitsForItsMilestoneKeyThenSmelts(GameTestHelper helper) {
        int id = GameTestIds.next();
        String key = "gametest/smelter_" + id;
        registerRecipe(helper, id, ironRecipe(Stages.milestoneStage(key), Items.RAW_IRON_BLOCK));
        MultiblockMachineBlockEntity machine = formed(helper, id);
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_IRON_BLOCK, 4));
        machine.energy().receiveEnergy(10_000, false);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.LOCKED, "A recipe behind an undone milestone key must not run, got " + machine.status());
            Progressions.recordCompletedKey(helper.getLevel().getServer(), id, key);
            helper.succeedWhen(() -> helper.assertTrue(machine.items().getStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0)).is(Items.IRON_INGOT),
                    "The Smelter should smelt once the milestone key is done"));
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void smelterStallsWithoutEnergyAndKeepsItsInputs(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.RAW_COPPER));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_COPPER, 4));

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.NO_ENERGY, "Status should be NO_ENERGY, got " + machine.status());
            helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed");
            helper.succeed();
        });
    }

    /** The {@code machine_unpowered} triggers each listened player received. */
    private static final Map<UUID, AtomicInteger> UNPOWERED = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        TriggerBus.subscribe(new TriggerBus.Listener() {
            @Override
            public boolean listens(String trigger) {
                return "machine_unpowered".equals(trigger);
            }

            @Override
            public void on(ServerPlayer player, TriggerEvent event) {
                AtomicInteger count = UNPOWERED.get(player.getUUID());
                if (count != null) {
                    count.incrementAndGet();
                }
            }
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 1200, batch = "replayed_machine")
    public static void aReplayedMachineReportsNoStarvingUntilItsInputsChangeThenStartsCountingAgain(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.RAW_COPPER));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        ServerPlayer player = TutorialContentGameTests.playerOn(helper);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, (long) id);
        AtomicInteger heard = new AtomicInteger();
        UNPOWERED.put(player.getUUID(), heard);
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_COPPER, 4));
        machine.items().setStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0), new ItemStack(Items.IRON_INGOT, 2));
        machine.markReplayed();

        helper.startSequence()
                .thenIdle(MachineBlockEntity.UNPOWERED_TICKS + 40)
                .thenExecute(() -> {
                    helper.assertTrue(machine.status() == MachineStatus.NO_ENERGY, "starving, got " + machine.status());
                    helper.assertTrue(heard.get() == 0, "a replayed machine reports nothing, heard " + heard.get());
                    machine.items().extractItem(MachineTypes.SMELTER.layout().outputSlot(0), 1, false);
                    helper.assertTrue(machine.replayed(), "taking from an output is no answer");
                    machine.items().insertItem(0, new ItemStack(Items.RAW_COPPER), false);
                    helper.assertTrue(!machine.replayed(), "loading its inputs is");
                })
                .thenIdle(MachineBlockEntity.UNPOWERED_TICKS - 40)
                .thenExecute(() -> helper.assertTrue(heard.get() == 0, "the 20 s start over, heard " + heard.get()))
                .thenWaitUntil(() -> helper.assertTrue(heard.get() == 1, "then it reports once, heard " + heard.get()))
                .thenExecute(() -> {
                    UNPOWERED.remove(player.getUUID());
                    TutorialContentGameTests.leaveServer(player);
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void retiredProgressionStopsTheSmelter(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.RAW_GOLD));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(id), null, true));
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_GOLD, 4));
        machine.energy().receiveEnergy(10_000, false);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(machine.status() == MachineStatus.STOPPED, "Status should be STOPPED, got " + machine.status());
            helper.assertTrue(machine.items().getStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0)).isEmpty(), "A retired progression's Smelter must not smelt");
            helper.assertTrue(machine.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void smelterTellsClientsItIsWorkingOnlyWhileItSmelts(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.DEEPSLATE_IRON_ORE));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        var registries = helper.getLevel().registryAccess();
        helper.assertFalse(machine.getUpdateTag(registries).getBoolean("working"), "A new Smelter should look idle");
        machine.energy().receiveEnergy(10_000, false);
        machine.items().setStackInSlot(0, new ItemStack(Items.DEEPSLATE_IRON_ORE, 2));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.getUpdateTag(registries).getBoolean("working"), "Clients should see the Smelter working while it smelts"))
                .thenWaitUntil(() -> helper.assertTrue(machine.items().getStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0)).is(Items.IRON_INGOT), "The craft should finish"))
                .thenWaitUntil(() -> helper.assertFalse(machine.getUpdateTag(registries).getBoolean("working"), "Clients should see the Smelter idle once its input is used up"))
                .thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void clientCopyOfTheSmelterReadsItsWorkingState(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        var registries = helper.getLevel().registryAccess();
        var tag = machine.getUpdateTag(registries);
        tag.putBoolean("working", true);

        MultiblockMachineBlockEntity client = new MultiblockMachineBlockEntity(machine.getType(), MachineTypes.SMELTER, machine.getBlockPos(), machine.getBlockState());
        client.loadWithComponents(tag, registries);

        helper.assertTrue(client.working() && client.bounds().equals(machine.bounds()), "The client copy should know it is working and where its parts are");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterKeepsItsStateAcrossSaveAndLoad(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        machine.items().setStackInSlot(1, new ItemStack(Items.RAW_IRON, 7));
        machine.energy().receiveEnergy(900, false);
        var registries = helper.getLevel().registryAccess();

        MultiblockMachineBlockEntity copy = new MultiblockMachineBlockEntity(machine.getType(), MachineTypes.SMELTER, machine.getBlockPos(), machine.getBlockState());
        copy.loadWithComponents(machine.saveWithoutMetadata(registries), registries);

        helper.assertTrue(copy.items().getStackInSlot(1).getCount() == 7, "Inventory should round-trip");
        helper.assertTrue(copy.energy().getEnergyStored() == 900, "Energy should round-trip");
        helper.assertTrue(copy.linkedProgressionId() == id, "Progression should round-trip");
        helper.assertTrue(copy.parts().equals(machine.parts()), "Parts should round-trip");
        helper.assertTrue(copy.original().is(ModBlocks.SMELTER_CONTROLLER.get()), "The replaced controller should round-trip");
        helper.succeed();
    }

    // ---- team ownership (D9) ------------------------------------------------------------------------------------

    private static InteractionResult use(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return helper.getBlockState(relative).useWithoutItem(helper.getLevel(), player,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    /** One test for every framework machine: they all open through {@code MachineBlockEntity.openMenu}. */
    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotOpenTheSmelter(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity smelter = formed(helper, id);
        FakePlayer stranger = playerOnProgression(helper, GameTestIds.next());
        BlockPos controller = CENTRE.offset(CONTROLLER);

        InteractionResult fromController = use(helper, stranger, controller);
        InteractionResult fromPart = use(helper, stranger, CENTRE.offset(BRICK));

        helper.assertTrue(fromController == MachineProgressions.REFUSED, "Another team's player must not open the Smelter, got " + fromController);
        helper.assertTrue(fromPart == MachineProgressions.REFUSED, "Nor through one of its parts, got " + fromPart);
        helper.assertFalse(smelter.stillValid(stranger), "Nor keep its menu open");
        helper.assertTrue(use(helper, playerOnProgression(helper, id), controller) != MachineProgressions.REFUSED, "The owning team opens it");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smelterFormsWithAKineticInputPortInItsHatch(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        Block port = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("arffornia:kinetic_input_port"));
        helper.assertTrue(port != Blocks.AIR, "arffornia:kinetic_input_port should be registered with Create loaded");
        helper.setBlock(built.at(FIREBOX), port.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));

        Multiblocks.Result result = wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.FORMED, "Smelter should form with a kinetic port, got " + result);
        MultiblockMachineBlockEntity machine = (MultiblockMachineBlockEntity) helper.getBlockEntity(built.at(CONTROLLER));
        helper.assertTrue(machine.kineticDrives().equals(List.of(helper.absolutePos(built.at(FIREBOX)))),
                "The port should be the Smelter's kinetic drive, got " + machine.kineticDrives());
        helper.assertTrue(helper.getBlockState(built.at(FIREBOX)).is(port), "The port should stay in place once formed");
        helper.succeed();
    }

    // ---- coal-fired layout ----------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void smelterDoesNotFormWithAnEnergyPortInItsHatch(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        helper.setBlock(built.at(FIREBOX), ModBlocks.ENERGY_INPUT_PORT.get());

        Multiblocks.Result result = wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));

        helper.assertTrue(result == Multiblocks.Result.INCOMPLETE, "The tier-0 Smelter takes no power port, got " + result);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void hopperOnTheInputPortFeedsOreAndCoalInTheHatchSmeltsIt(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.IRON_ORE));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        Built built = new Built(Map.of(), Rotation.NONE, Mirror.NONE);
        BlockPos hopper = built.at(INPUT_PORT).above();
        helper.setBlock(hopper, Blocks.HOPPER);
        ((HopperBlockEntity) helper.getBlockEntity(hopper)).setItem(0, new ItemStack(Items.IRON_ORE, 2));
        IItemHandler hatch = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(FIREBOX), Direction.NORTH);

        ItemStack fuelRest = hatch.insertItem(0, new ItemStack(Items.COAL), false);

        helper.assertTrue(fuelRest.isEmpty(), "The hatch should take coal");
        IItemHandler tap = capability(helper, Capabilities.ItemHandler.BLOCK, built.at(OUTPUT_PORT), Direction.WEST);
        helper.succeedWhen(() -> {
            boolean ingotAtTheTap = false;
            for (int slot = 0; slot < tap.getSlots(); slot++) {
                ingotAtTheTap |= tap.extractItem(slot, 1, true).is(Items.IRON_INGOT);
            }
            helper.assertTrue(ingotAtTheTap, "Ingots should reach the output port, status " + machine.status()
                    + ", inputs " + machine.items().getStackInSlot(0) + ", fuel " + machine.fuel().getStackInSlot(0));
            helper.assertTrue(machine.energy().getEnergyStored() == 0, "No FE may be involved");
        });
    }

    /** Own batch: a player from another test standing near would take it apart early. */
    @GameTest(template = PLATFORM, batch = "smelter_legacy_layout", timeoutTicks = 200)
    public static void smelterFormedWithTheOldLayoutWaitsForAPlayerThenComesApartAndDropsWhatItHeld(GameTestHelper helper) {
        int id = GameTestIds.next();
        Built built = build(helper, Rotation.NONE, Mirror.NONE);
        wrench(helper, playerOnProgression(helper, id), built.at(CONTROLLER));
        SmelterBlockEntity machine = (SmelterBlockEntity) helper.getBlockEntity(built.at(CONTROLLER));
        machine.items().setStackInSlot(0, new ItemStack(Items.RAW_GOLD, 5));
        machine.items().setStackInSlot(MachineTypes.SMELTER.layout().outputSlot(0), new ItemStack(Items.GOLD_INGOT, 3));
        machine.fuel().insertItem(0, new ItemStack(Items.COAL, 4), false);

        machine.loadWithComponents(legacySave(helper, machine), helper.getLevel().registryAccess());

        helper.assertTrue(machine.legacyLayout(), "A save without a layout predates the coal-fired Smelter");
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(helper.getBlockEntity(built.at(CONTROLLER)) == machine && !machine.parts().isEmpty(),
                    "With no player near, the old Smelter should wait instead of dropping its items to despawn");
            helper.assertTrue(dropped(helper, built.at(CONTROLLER), Items.RAW_GOLD) == 0, "Nothing should drop before a player comes");
            ServerPlayer visitor = joined(helper);
            helper.runAfterDelay(100, () -> leave(visitor));
            Vec3 near = Vec3.atCenterOf(helper.absolutePos(built.at(CONTROLLER).above(6)));
            visitor.teleportTo(near.x, near.y, near.z);
            helper.succeedWhen(() -> {
                helper.assertBlockPresent(ModBlocks.SMELTER_CONTROLLER.get(), built.at(CONTROLLER));
                assertBlocksRestored(helper, built, BlockPos.ZERO.below(64));
                helper.assertTrue(dropped(helper, built.at(CONTROLLER), Items.RAW_GOLD) == 5, "The inputs should drop");
                helper.assertTrue(dropped(helper, built.at(CONTROLLER), Items.GOLD_INGOT) == 3, "The outputs should drop");
                helper.assertTrue(dropped(helper, built.at(CONTROLLER), Items.COAL) == 4, "The fuel should drop");
                leave(visitor);
            });
        });
    }

    @GameTest(template = PLATFORM, batch = "smelter_legacy_save")
    public static void oldSmelterSavedBeforeItComesApartStaysMarkedAsOld(GameTestHelper helper) {
        int id = GameTestIds.next();
        SmelterBlockEntity machine = (SmelterBlockEntity) formed(helper, id);
        var registries = helper.getLevel().registryAccess();
        CompoundTag current = machine.saveWithoutMetadata(registries);
        machine.loadWithComponents(legacySave(helper, machine), registries);

        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);

        helper.assertTrue(machine.legacyLayout(), "Saving a waiting old Smelter must not mark it as current");
        machine.loadWithComponents(current, registries);
        helper.succeed();
    }

    private static CompoundTag legacySave(GameTestHelper helper, SmelterBlockEntity machine) {
        CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.remove("layout");
        return saved;
    }

    /** Scheduled work stops once a test passes, so a joined player leaves on success and, as a fallback, before the timeout. */
    private static void leave(ServerPlayer player) {
        if (player.server.getPlayerList().getPlayer(player.getUUID()) == player) {
            player.server.getPlayerList().remove(player);
        }
    }

    /** A player in the level, with NeoForge's mock connection so mod payloads sent on join are accepted. */
    private static ServerPlayer joined(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "smelt" + GameTestIds.next()), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static int dropped(GameTestHelper helper, BlockPos relative, Item item) {
        AABB around = new AABB(helper.absolutePos(relative)).inflate(2.0);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, around, entity -> entity.getItem().is(item)).stream()
                .mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    @GameTest(template = PLATFORM)
    public static void smelterSavedWithTheCoalLayoutStaysFormedAfterLoad(GameTestHelper helper) {
        int id = GameTestIds.next();
        SmelterBlockEntity machine = (SmelterBlockEntity) formed(helper, id);
        var registries = helper.getLevel().registryAccess();

        machine.loadWithComponents(machine.saveWithoutMetadata(registries), registries);

        helper.assertFalse(machine.legacyLayout(), "A Smelter saved with the current layout must stay formed");
        helper.succeed();
    }

    // ---- screen data (decision 2026-12-16: the vanilla schematic screen) -----------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void theScreenIsToldTheRecipeTimeAndThatTheFireDrivesTheCraft(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.GOLD_ORE));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        machine.items().setStackInSlot(0, new ItemStack(Items.GOLD_ORE, 64));
        machine.fuel().insertItem(0, new ItemStack(Items.COAL, 2), false);

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(machine.status() == MachineStatus.RUNNING, "The Smelter should run on coal, got " + machine.status());
            helper.assertTrue(machine.data().get(MachineData.TIME) == 10, "The screen should get the recipe's 10 ticks, got "
                    + machine.data().get(MachineData.TIME));
            helper.assertTrue(machine.data().get(MachineData.DRIVE) == MachineData.DRIVE_FUEL, "The fire should drive the craft, got "
                    + machine.data().get(MachineData.DRIVE));
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void aSmelterPaidFromItsBufferTellsTheScreenItRunsOnEnergy(GameTestHelper helper) {
        int id = GameTestIds.next();
        registerRecipe(helper, id, ironRecipe(id, Items.DEEPSLATE_GOLD_ORE));
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        machine.items().setStackInSlot(0, new ItemStack(Items.DEEPSLATE_GOLD_ORE, 64));
        machine.fuel().insertItem(0, new ItemStack(Items.COAL, 2), false);
        machine.energy().receiveEnergy(10_000, false);

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(machine.data().get(MachineData.DRIVE) == MachineData.DRIVE_ENERGY, "FE comes before fuel, got drive "
                    + machine.data().get(MachineData.DRIVE));
            helper.assertTrue(machine.fuel().getStackInSlot(0).getCount() == 2, "No coal should burn while FE pays");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void theClientMenuKnowsWhichMachineItShowsAndPutsItsSlotsWhereTheServerDoes(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id, id);
        FakePlayer player = player(helper, id);
        MachineMenu server = new MachineMenu(1, player.getInventory(), machine);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        MachineMenu.writeOpenData(buf, machine.getBlockPos(), machine.type().id(), machine.type().layout(), machine.fuelSlot() != null,
                machine.menuTank() != null, MachinePorts.entries(machine, MachinePorts.positions(machine)));

        MachineMenu client = new MachineMenu(1, player.getInventory(), buf);

        helper.assertTrue(client.machineId().equals(MachineTypes.SMELTER.id()), "The client menu should know it shows a Smelter, got " + client.machineId());
        helper.assertTrue(client.slots.size() == server.slots.size(), "Both menus should have the same slots");
        for (int i = 0; i < server.slots.size(); i++) {
            Slot a = server.slots.get(i);
            Slot b = client.slots.get(i);
            helper.assertTrue(a.x == b.x && a.y == b.y, "Slot " + i + " should be at " + a.x + "," + a.y + " on both sides, client has " + b.x + "," + b.y);
        }
        helper.succeed();
    }

    /** The owner with the machine's menu open, as the server holds it while the screen shows. */
    private static MachineMenu openMenu(FakePlayer player, MultiblockMachineBlockEntity machine) {
        MachineMenu menu = new MachineMenu(7, player.getInventory(), machine);
        player.containerMenu = menu;
        return menu;
    }

    private static int portIndex(GameTestHelper helper, MultiblockMachineBlockEntity machine, BlockPos relative) {
        return MachinePorts.positions(machine).indexOf(helper.absolutePos(new Built(Map.of(), Rotation.NONE, Mirror.NONE).at(relative)));
    }

    private static Set<Direction> outsideFaces(GameTestHelper helper, MultiblockMachineBlockEntity machine, BlockPos port) {
        Set<Direction> faces = EnumSet.noneOf(Direction.class);
        for (Direction face : Direction.values()) {
            BlockPos next = port.relative(face);
            if (!machine.parts().contains(next) && !next.equals(machine.getBlockPos())) {
                faces.add(face);
            }
        }
        return faces;
    }

    @GameTest(template = PLATFORM)
    public static void portsPanelSwitchesAPortOffOnEveryOutsideFaceAndTheClientSeesIt(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        FakePlayer owner = playerOnProgression(helper, id);
        MachineMenu menu = openMenu(owner, machine);
        int index = portIndex(helper, machine, INPUT_PORT);
        BlockPos port = helper.absolutePos(new Built(Map.of(), Rotation.NONE, Mirror.NONE).at(INPUT_PORT));
        MultiblockPartBlockEntity part = (MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(port);
        Set<Direction> outside = outsideFaces(helper, machine, port);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        MachineMenu.writeOpenData(buf, machine.getBlockPos(), machine.type().id(), machine.type().layout(), machine.fuelSlot() != null,
                machine.menuTank() != null, MachinePorts.entries(machine, MachinePorts.positions(machine)));
        MachineMenu client = new MachineMenu(7, owner.getInventory(), buf);
        menu.setSynchronizer(toClient(client));

        boolean off = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, index, false));
        MachinePorts.State afterOff = MachinePorts.state(machine, port);
        boolean allOff = outside.stream().allMatch(face -> part.side(face) == SideMode.NONE);
        menu.broadcastChanges();
        MachinePorts.State clientAfterOff = client.portState(index);
        boolean on = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, index, true));
        menu.broadcastChanges();
        MachinePorts.State clientAfterOn = client.portState(index);

        helper.assertTrue(index >= 0, "The input port should be listed in the Ports panel");
        helper.assertTrue(!outside.isEmpty(), "The input port shows faces outside the structure");
        helper.assertTrue(off && allOff && afterOff == MachinePorts.State.OFF, "Switching it off should close every outside face, got " + afterOff);
        helper.assertTrue(on && MachinePorts.state(machine, port) == MachinePorts.State.ON, "Switching it on should open them again");
        helper.assertTrue(client.ports().size() == menu.ports().size() && client.ports().get(index).kind() == PortKind.ITEM_INPUT,
                "The client menu should list the same ports, got " + client.ports());
        helper.assertTrue(clientAfterOff == MachinePorts.State.OFF && clientAfterOn == MachinePorts.State.ON,
                "The client should see the port go off then on, got " + clientAfterOff + " then " + clientAfterOn);
        helper.succeed();
    }

    /** Sends the server menu's data slots as the game does: through a 16-bit packet field, sign extended on the way in. */
    private static ContainerSynchronizer toClient(MachineMenu client) {
        return new ContainerSynchronizer() {
            @Override
            public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> items, ItemStack carried, int[] data) {
                for (int i = 0; i < data.length; i++) {
                    client.setData(i, (short) data[i]);
                }
            }

            @Override
            public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            }

            @Override
            public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
            }

            @Override
            public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
                client.setData(id, (short) value);
            }
        };
    }

    @GameTest(template = PLATFORM)
    public static void portsPanelPartlyOffWhenTheWrenchClosedOneFace(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        BlockPos port = helper.absolutePos(new Built(Map.of(), Rotation.NONE, Mirror.NONE).at(OUTPUT_PORT));
        MultiblockPartBlockEntity part = (MultiblockPartBlockEntity) helper.getLevel().getBlockEntity(port);
        Set<Direction> outside = outsideFaces(helper, machine, port);

        part.cycleSide(outside.iterator().next());

        helper.assertTrue(outside.size() >= 2, "The corner output port should show several faces outside, got " + outside);
        helper.assertTrue(MachinePorts.state(machine, port) == MachinePorts.State.PARTIAL,
                "One closed face of several should read partly off, got " + MachinePorts.state(machine, port));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void portStatesSurviveTheSixteenBitDataSlotsUpToTheSixteenthPort(GameTestHelper helper) {
        List<MachinePorts.State> states = new ArrayList<>(Collections.nCopies(MachinePorts.MAX, MachinePorts.State.ON));
        states.set(7, MachinePorts.State.OFF);
        states.set(8, MachinePorts.State.PARTIAL);
        states.set(15, MachinePorts.State.OFF);
        List<MachinePorts.Entry> ports = Collections.nCopies(MachinePorts.MAX, new MachinePorts.Entry(PortKind.ITEM_INPUT, Direction.UP));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        MachineMenu.writeOpenData(buf, helper.absolutePos(BlockPos.ZERO), MachineTypes.SMELTER.id(), MachineTypes.SMELTER.layout(), true, true, ports);
        MachineMenu client = new MachineMenu(7, playerOnProgression(helper, GameTestIds.next()).getInventory(), buf);

        for (int slot = 0; slot < MachinePorts.STATE_SLOTS; slot++) {
            client.setData(MachineData.COUNT + slot, (short) MachinePorts.pack(states, slot));
        }

        for (int i = 0; i < states.size(); i++) {
            helper.assertTrue(client.portState(i) == states.get(i),
                    "Port " + i + " should read " + states.get(i) + " after the trip, got " + client.portState(i));
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void portToggleIsRefusedForAStrangerAFarPlayerAClosedMenuOrABadIndex(GameTestHelper helper) {
        int id = GameTestIds.next();
        MultiblockMachineBlockEntity machine = formed(helper, id);
        BlockPos port = helper.absolutePos(new Built(Map.of(), Rotation.NONE, Mirror.NONE).at(INPUT_PORT));
        int index = portIndex(helper, machine, INPUT_PORT);
        FakePlayer owner = playerOnProgression(helper, id);
        MachineMenu menu = openMenu(owner, machine);
        FakePlayer stranger = playerOnProgression(helper, GameTestIds.next());
        MachineMenu strangerMenu = openMenu(stranger, machine);
        FakePlayer far = playerOnProgression(helper, id);
        MachineMenu farMenu = openMenu(far, machine);
        Vec3 away = helper.absoluteVec(new Vec3(2.5, 1, 40.5));
        far.moveTo(away.x, away.y, away.z, 0, 0);
        FakePlayer closed = playerOnProgression(helper, id);

        boolean byStranger = ServerboundTogglePortPacket.apply(stranger, new ServerboundTogglePortPacket(strangerMenu.containerId, index, false));
        boolean byFar = ServerboundTogglePortPacket.apply(far, new ServerboundTogglePortPacket(farMenu.containerId, index, false));
        boolean byClosed = ServerboundTogglePortPacket.apply(closed, new ServerboundTogglePortPacket(menu.containerId, index, false));
        boolean wrongMenu = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId + 1, index, false));
        boolean negative = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, -1, false));
        boolean past = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, menu.ports().size(), false));
        boolean huge = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, Integer.MAX_VALUE, false));

        helper.assertTrue(!byStranger, "A player of another progression must not switch a port");
        helper.assertTrue(!byFar, "A player out of reach must not switch a port");
        helper.assertTrue(!byClosed, "A player without the menu open must not switch a port");
        helper.assertTrue(!wrongMenu, "A payload naming another menu must be refused");
        helper.assertTrue(!negative && !past && !huge, "A port index out of range must be refused");
        helper.assertTrue(MachinePorts.state(machine, port) == MachinePorts.State.ON, "The port must stay on, got " + MachinePorts.state(machine, port));

        helper.getLevel().setBlockAndUpdate(port, Blocks.AIR.defaultBlockState());
        boolean afterBreak = ServerboundTogglePortPacket.apply(owner, new ServerboundTogglePortPacket(menu.containerId, index, false));

        helper.assertTrue(!afterBreak, "A port broken while the menu stays open must not be switched");
        helper.succeed();
    }
}
