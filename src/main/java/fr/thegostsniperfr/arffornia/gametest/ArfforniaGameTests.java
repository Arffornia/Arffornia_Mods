package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;
import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.InMemoryProgressionBackend;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.CrafterBlockEntity;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundPlaceRecipePacket;
import fr.thegostsniperfr.arffornia.network.ServerboundSelectRecipePacket;
import fr.thegostsniperfr.arffornia.progression.MilestoneResult;
import fr.thegostsniperfr.arffornia.progression.MachineProgressions;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventSender;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.CrafterRecipes;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.screen.CrafterMenu;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.GlobalPos;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Headless GameTests for the Crafter and the Space Elevator, run by {@code ./gradlew runGameTestServer} against the
 * in-memory {@link InMemoryProgressionBackend} ({@code -Darffornia.backend=fake}).
 * <p>
 * Tests in a batch run in parallel against the shared fake, so each test uses its own ids (see {@link #GameTestIds.next()}).
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class ArfforniaGameTests {
    /** 5x4x5 template: stone floor at y=0, air above. */
    private static final String PLATFORM = "platform";
    /** Crafter / elevator master position inside the template (part block goes to y=2). */
    private static final BlockPos MACHINE = new BlockPos(2, 1, 2);

    private ArfforniaGameTests() {
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static InMemoryProgressionBackend fake() {
        return ProgressionBackends.fake();
    }

    private static FakePlayer player(GameTestHelper helper, String name, Vec3 relativePos) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 abs = helper.absoluteVec(relativePos);
        player.moveTo(abs.x, abs.y, abs.z, 0, 0);
        return player;
    }

    /** A player standing next to the machine. */
    private static FakePlayer playerNearMachine(GameTestHelper helper, String name) {
        return player(helper, name, new Vec3(0.5, 1, 0.5));
    }

    /** A Crafter recipe cobblestone -> stone, gated by milestone {@code milestoneId}. */
    private static MachineRecipe recipe(int milestoneId, int energy, int time) {
        return new MachineRecipe(CrafterRecipes.MACHINE, Optional.of(CrafterRecipes.milestoneStage(milestoneId)),
                List.of(SizedIngredient.of(Items.COBBLESTONE, 1)), List.of(new ItemStack(Items.STONE)), energy, time);
    }

    /** Adds a recipe to the live recipe manager, as if a datapack provided it, and returns its id. */
    private static ResourceLocation registerRecipe(GameTestHelper helper, int id, MachineRecipe recipe) {
        ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "test/crafter_" + id);
        RecipeManager manager = helper.getLevel().getServer().getRecipeManager();
        List<RecipeHolder<?>> recipes = new ArrayList<>(manager.getRecipes());
        recipes.removeIf(holder -> holder.id().equals(recipeId));
        recipes.add(new RecipeHolder<>(recipeId, recipe));
        manager.replaceRecipes(recipes);
        return recipeId;
    }

    /** The server already knows this progression (as after a login or a refresh), with these milestones completed. */
    private static void knowProgression(GameTestHelper helper, long progressionId, Integer... completed) {
        fake().createProgression(progressionId);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(progressionId, Set.of(completed), null, false));
    }

    /** Completes a milestone on the website and in the server's copy. */
    private static void unlock(GameTestHelper helper, long progressionId, int milestoneId) {
        fake().completeMilestone(progressionId, milestoneId);
        MinecraftServer server = helper.getLevel().getServer();
        ProgressionSnapshot current = Progressions.find(server, progressionId).orElseThrow();
        Set<Integer> completed = new HashSet<>(current.completedMilestones());
        completed.add(milestoneId);
        Progressions.store(server, new ProgressionSnapshot(progressionId, completed, current.currentMilestoneId(), current.retired()));
    }

    /** The player's active progression as last synced from the website. */
    private static void setActiveProgression(ServerPlayer player, long progressionId) {
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progressionId);
    }

    /** {@code owner}, whose active progression is {@code progressionId}, places a Crafter. */
    private static CrafterBlockEntity placeCrafter(GameTestHelper helper, ServerPlayer owner, long progressionId) {
        knowProgression(helper, progressionId);
        setActiveProgression(owner, progressionId);
        placeMachine(helper, owner, ModBlocks.CRAFTER_BLOCK.get());
        CrafterBlockEntity be = (CrafterBlockEntity) helper.getBlockEntity(MACHINE);
        helper.assertTrue(be.linkedProgressionId() == progressionId, "Crafter should be linked to progression " + progressionId);
        return be;
    }

    private static SpaceElevatorBlockEntity placeElevator(GameTestHelper helper, ServerPlayer owner, long progressionId) {
        knowProgression(helper, progressionId);
        setActiveProgression(owner, progressionId);
        placeMachine(helper, owner, ModBlocks.SPACE_ELEVATOR.get());
        SpaceElevatorBlockEntity be = (SpaceElevatorBlockEntity) helper.getBlockEntity(MACHINE);
        helper.assertTrue(be.getLinkedProgressionId() == progressionId, "Elevator should be linked to progression " + progressionId);
        // The platform has no room for the tower; these tests are about delivering, which opens with the foundation.
        be.assumeBuilt(ElevatorPhases.DELIVERY_PHASE);
        return be;
    }

    /** Places the master block as a player would: the block's own placement hook adds the part block and links it. */
    private static void placeMachine(GameTestHelper helper, ServerPlayer placer, Block block) {
        BlockState state = block.defaultBlockState();
        helper.setBlock(MACHINE, state);
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(MACHINE), state, placer, new ItemStack(block));
    }

    private static CrafterBlockEntity readyToCraft(GameTestHelper helper, ServerPlayer owner, long progressionId, ResourceLocation recipeId) {
        CrafterBlockEntity be = placeCrafter(helper, owner, progressionId);
        be.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        be.energy().receiveEnergy(1000, false);
        be.selectRecipe(recipeId);
        return be;
    }

    private static CrafterMenu openCrafter(ServerPlayer player, CrafterBlockEntity be) {
        CrafterMenu menu = new CrafterMenu(1, player.getInventory(), be);
        player.containerMenu = menu; // FakePlayer.openMenu is a no-op
        return menu;
    }

    private static SpaceElevatorMenu openElevator(ServerPlayer player, SpaceElevatorBlockEntity be) {
        SpaceElevatorMenu menu = new SpaceElevatorMenu(1, player.getInventory(), be);
        player.containerMenu = menu;
        return menu;
    }

    private static String elevatorKey(int id) {
        return "gametest/elevator_" + id;
    }

    /** A stage 1 milestone without prerequisites, published in the model, so it is available. */
    private static ArfforniaApiDtos.MilestoneDetails milestone(GameTestHelper helper, int id, int amount) {
        return milestone(helper, id, amount, 1);
    }

    private static ArfforniaApiDtos.MilestoneDetails milestone(GameTestHelper helper, int id, int amount, int stage, String... requires) {
        fake().putModelMilestone(elevatorKey(id), stage, requires);
        ProgressionModels.apply(helper.getLevel().getServer(), ProgressionModel.of(fake().model(), "test-" + elevatorKey(id)));
        return new ArfforniaApiDtos.MilestoneDetails(id, elevatorKey(id), "Test milestone " + id, "", 1, 1, 0,
                Collections.emptyList(),
                List.of(new ArfforniaApiDtos.MilestoneRequirement("minecraft:iron_ingot", "Iron Ingot", amount)));
    }

    // ---- Crafter: crafting and energy -------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void crafterCraftsWithEnergy(GameTestHelper helper) {
        int id = GameTestIds.next();
        // energy < time: before the ceil fix this recipe cost 0 FE.
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 10, 20));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        unlock(helper, id, id);
        be.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        be.energy().receiveEnergy(1000, false);
        be.selectRecipe(recipeId);

        helper.succeedWhen(() -> {
            ItemStack out = be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS);
            helper.assertTrue(out.is(Items.STONE) && out.getCount() >= 1, "Crafter should produce stone");
            helper.assertTrue(be.energy().getEnergyStored() <= 1000 - 20, "One craft of 20 ticks should draw at least 1 FE per tick, energy=" + be.energy().getEnergyStored());
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void crafterStallsWithoutEnergy(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 400, 20));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        unlock(helper, id, id);
        be.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        be.selectRecipe(recipeId);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).isEmpty(), "No output without energy");
            helper.assertTrue(be.progress() == 0, "No progress without energy");
            helper.assertTrue(be.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void crafterStopsWhenOutputIsFull(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 5));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        unlock(helper, id, id);
        be.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        be.items().setStackInSlot(CrafterBlockEntity.INPUT_SLOTS, new ItemStack(Items.STONE, 64));
        be.selectRecipe(recipeId);

        helper.runAfterDelay(40, () -> {
            helper.assertTrue(be.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed when the output is full");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void crafterConsumesTaggedIngredientsAcrossSlots(GameTestHelper helper) {
        int id = GameTestIds.next();
        MachineRecipe recipe = new MachineRecipe(CrafterRecipes.MACHINE, Optional.empty(),
                List.of(new SizedIngredient(Ingredient.of(ItemTags.LOGS), 3)),
                List.of(new ItemStack(Items.STONE, 2), new ItemStack(Items.STICK, 1)), 0, 5);
        ResourceLocation recipeId = registerRecipe(helper, id, recipe);
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        be.items().setStackInSlot(0, new ItemStack(Items.OAK_LOG, 2));
        be.items().setStackInSlot(4, new ItemStack(Items.BIRCH_LOG, 2));
        be.selectRecipe(recipeId);

        helper.succeedWhen(() -> {
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).is(Items.STONE)
                    && be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).getCount() == 2, "Main result should be 2 stone");
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS + 1).is(Items.STICK), "Second result should be a stick");
            int logsLeft = be.items().getStackInSlot(0).getCount() + be.items().getStackInSlot(4).getCount();
            helper.assertTrue(logsLeft == 1, "Three logs of any kind should be consumed, left=" + logsLeft);
        });
    }

    @GameTest(template = PLATFORM)
    public static void crafterKeepsStateAcrossSaveAndLoad(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 200));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        be.items().setStackInSlot(3, new ItemStack(Items.COBBLESTONE, 7));
        be.energy().receiveEnergy(500, false);
        be.selectRecipe(recipeId);

        var registries = helper.getLevel().registryAccess();
        var tag = be.saveWithoutMetadata(registries);
        CrafterBlockEntity copy = new CrafterBlockEntity(be.getBlockPos(), be.getBlockState());
        copy.loadWithComponents(tag, registries);

        helper.assertTrue(copy.items().getStackInSlot(3).getCount() == 7, "Inventory should round-trip");
        helper.assertTrue(copy.energy().getEnergyStored() == 500, "Energy should round-trip");
        helper.assertTrue(copy.linkedProgressionId() == id, "Linked progression should round-trip");
        helper.assertTrue(recipeId.equals(copy.selectedRecipeId()), "Selected recipe should round-trip");
        helper.succeed();
    }

    /** The keys a Crafter saved before it ran on the machine framework, as found in existing worlds. */
    @GameTest(template = PLATFORM)
    public static void crafterLoadsASaveFromBeforeTheMachineFramework(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 200));
        var registries = helper.getLevel().registryAccess();
        ItemStackHandler savedInventory = new ItemStackHandler(11);
        savedInventory.setStackInSlot(3, new ItemStack(Items.COBBLESTONE, 7));
        savedInventory.setStackInSlot(10, new ItemStack(Items.STICK, 2));
        CompoundTag saved = new CompoundTag();
        saved.put("inventory", savedInventory.serializeNBT(registries));
        saved.putInt("energy", 4321);
        saved.putLong("linkedProgressionId", id);
        saved.putString("selectedRecipe", recipeId.toString());
        saved.putInt("progress", 50);
        saved.putInt("maxProgress", 200);
        CrafterBlockEntity be = new CrafterBlockEntity(helper.absolutePos(MACHINE), ModBlocks.CRAFTER_BLOCK.get().defaultBlockState());

        be.loadWithComponents(saved, registries);

        helper.assertTrue(be.items().getStackInSlot(3).is(Items.COBBLESTONE) && be.items().getStackInSlot(3).getCount() == 7, "Inputs should be kept");
        helper.assertTrue(be.items().getStackInSlot(10).is(Items.STICK) && be.items().getStackInSlot(10).getCount() == 2, "Outputs should be kept");
        helper.assertTrue(be.energy().getEnergyStored() == 4321, "Energy should be kept, got " + be.energy().getEnergyStored());
        helper.assertTrue(be.linkedProgressionId() == id, "Linked progression should be kept");
        helper.assertTrue(recipeId.equals(be.selectedRecipeId()), "Selected recipe should be kept");
        helper.assertTrue(be.progress() == 50, "Progress should be kept, got " + be.progress());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void crafterFacesTakeInputsAndGiveOutputsUntilWrenched(GameTestHelper helper) {
        int id = GameTestIds.next();
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        be.items().setStackInSlot(CrafterBlockEntity.INPUT_SLOTS, new ItemStack(Items.STONE, 3));
        BlockPos pos = be.getBlockPos();
        IItemHandler north = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH);
        IItemHandler bottom = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);

        helper.assertTrue(north.insertItem(0, new ItemStack(Items.COBBLESTONE), false).isEmpty(), "A side face should accept inputs");
        helper.assertTrue(be.items().getStackInSlot(0).is(Items.COBBLESTONE), "The input should land in the grid");
        helper.assertTrue(ItemHandlerHelper.insertItem(bottom, new ItemStack(Items.COBBLESTONE), true).getCount() == 1, "The bottom face must not accept inputs");
        helper.assertTrue(bottom.extractItem(0, 1, false).is(Items.STONE), "The bottom face should give outputs");
        helper.assertTrue(north.extractItem(0, 1, true).isEmpty(), "A side face must not give inputs back");

        helper.assertTrue(be.cycleSide(Direction.NORTH).orElseThrow() == SideMode.OUTPUT, "The wrench should switch the face to output");
        IItemHandler wrenched = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH);
        helper.assertTrue(wrenched.extractItem(0, 1, false).is(Items.STONE), "A face switched to output should give outputs");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void removingCrafterRemovesPartBlock(GameTestHelper helper) {
        int id = GameTestIds.next();
        placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        helper.destroyBlock(MACHINE);
        helper.assertBlockNotPresent(ModBlocks.CRAFTER_PART_BLOCK.get(), MACHINE.above());
        helper.succeed();
    }

    // ---- Crafter: recipe selection validation -----------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void selectRecipeAcceptedWhenUnlocked(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        unlock(helper, id, id);
        openCrafter(player, be);

        helper.assertTrue(ServerboundSelectRecipePacket.processOnServer(player, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId))),
                "Selection should be accepted");
        helper.assertTrue(recipeId.equals(be.selectedRecipeId()), "Recipe should be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void selectRecipeRejectedForLockedMilestone(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        openCrafter(player, be); // milestone NOT completed

        helper.assertFalse(ServerboundSelectRecipePacket.processOnServer(player, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId))),
                "Selection must be rejected");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void selectRecipeRejectedWithoutOpenMenu(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        unlock(helper, id, id); // unlocked, but the menu is not open

        helper.assertFalse(ServerboundSelectRecipePacket.processOnServer(player, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId))),
                "Selection must be rejected");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void selectRecipeRejectedFromFarAway(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        CrafterBlockEntity be = placeCrafter(helper, owner, id);
        unlock(helper, id, id);
        FakePlayer far = player(helper, "far" + id, new Vec3(2.5, 1, 40.5));
        openCrafter(far, be);

        helper.assertFalse(ServerboundSelectRecipePacket.processOnServer(far, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId))),
                "Remote selection must be rejected");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void selectRecipeRejectedForNonCrafterRecipe(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        openCrafter(player, be);

        helper.assertFalse(ServerboundSelectRecipePacket.processOnServer(player, new ServerboundSelectRecipePacket(be.getBlockPos(),
                Optional.of(ResourceLocation.withDefaultNamespace("stick")))), "A vanilla recipe must be rejected");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void placeRecipeMovesIngredientsWhenUnlocked(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        unlock(helper, id, id);
        player.getInventory().setItem(5, new ItemStack(Items.COBBLESTONE, 10));
        openCrafter(player, be);

        helper.assertTrue(ServerboundPlaceRecipePacket.processOnServer(player, new ServerboundPlaceRecipePacket(be.getBlockPos(), recipeId)),
                "Placement should be accepted");
        helper.assertTrue(recipeId.equals(be.selectedRecipeId()), "Recipe should be selected");
        helper.assertTrue(be.items().getStackInSlot(0).is(Items.COBBLESTONE) && be.items().getStackInSlot(0).getCount() == 1,
                "One cobblestone should be in the grid");
        helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == 9, "One cobblestone should leave the inventory");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void placeRecipeRejectedForLockedStage(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer player = playerNearMachine(helper, "p" + id);
        CrafterBlockEntity be = placeCrafter(helper, player, id);
        player.getInventory().setItem(5, new ItemStack(Items.COBBLESTONE, 10));
        openCrafter(player, be);

        helper.assertFalse(ServerboundPlaceRecipePacket.processOnServer(player, new ServerboundPlaceRecipePacket(be.getBlockPos(), recipeId)),
                "Placement must be rejected");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.assertTrue(player.getInventory().countItem(Items.COBBLESTONE) == 10, "Inventory must be untouched");
        helper.succeed();
    }

    // ---- Machine recipe type ----------------------------------------------------------------------------------

    private static final String MACHINE_RECIPE_JSON = """
            {
              "type": "arffornia:machine",
              "machine": "arffornia:crafter",
              "stage": "arffornia:milestone/7",
              "ingredients": [
                {"ingredient": {"tag": "minecraft:logs"}, "count": 3},
                {"ingredient": {"item": "minecraft:redstone"}, "count": 2}
              ],
              "results": [{"id": "minecraft:stone", "count": 4, "components": {"minecraft:custom_name": "\\"Named\\""}}],
              "energy": 4000,
              "time": 100
            }
            """;

    @GameTest(template = PLATFORM)
    public static void machineRecipeSurvivesJsonAndNetworkRoundTrip(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        var json = JsonParser.parseString(MACHINE_RECIPE_JSON);

        var decoded = Recipe.CODEC.parse(ops, json).getOrThrow();
        helper.assertTrue(decoded instanceof MachineRecipe, "type arffornia:machine should decode to MachineRecipe");
        MachineRecipe recipe = (MachineRecipe) decoded;
        helper.assertTrue(recipe.stage().equals(Optional.of("arffornia:milestone/7")), "stage key should be kept");
        helper.assertTrue(recipe.ingredients().get(0).count() == 3 && recipe.ingredients().get(0).ingredient().test(new ItemStack(Items.SPRUCE_LOG)),
                "tag ingredient with count should be kept");
        helper.assertTrue(recipe.mainResult().has(DataComponents.CUSTOM_NAME), "result components should be kept");

        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        MachineRecipe.STREAM_CODEC.encode(buf, recipe);
        MachineRecipe synced = MachineRecipe.STREAM_CODEC.decode(buf);

        // The network form resolves tags into item lists, so ingredients are compared by the items they accept.
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            SizedIngredient expected = recipe.ingredients().get(i);
            SizedIngredient actual = synced.ingredients().get(i);
            helper.assertTrue(expected.count() == actual.count() && itemsOf(expected).equals(itemsOf(actual)), "ingredient " + i + " changed over the network");
        }
        MachineRecipe withoutIngredients = new MachineRecipe(recipe.machine(), recipe.stage(), synced.ingredients(), recipe.results(), recipe.energy(), recipe.time());
        var before = MachineRecipe.CODEC.codec().encodeStart(ops, withoutIngredients).getOrThrow();
        var after = MachineRecipe.CODEC.codec().encodeStart(ops, synced).getOrThrow();
        helper.assertTrue(before.equals(after), "network round trip changed the recipe: " + before + " vs " + after);
        helper.succeed();
    }

    private static Set<Item> itemsOf(SizedIngredient ingredient) {
        return Arrays.stream(ingredient.ingredient().getItems()).map(ItemStack::getItem).collect(Collectors.toSet());
    }

    @GameTest(template = PLATFORM)
    public static void machineRecipeRejectsEmptyIngredients(GameTestHelper helper) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var json = JsonParser.parseString("""
                {"type": "arffornia:machine", "machine": "arffornia:crafter", "ingredients": [], "results": [{"id": "minecraft:stone"}]}
                """);
        helper.assertTrue(Recipe.CODEC.parse(ops, json).isError(), "empty ingredients must not load");
        helper.succeed();
    }

    // ---- Space Elevator ---------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM)
    public static void elevatorIgnoresThePlacingClickRepeatingOntoIt(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        FakePlayer other = playerNearMachine(helper, "other" + id);
        long placedAt = helper.getLevel().getGameTime();

        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);

        helper.assertTrue(be.isPlacementClickEcho(owner.getUUID(), placedAt + 4), "The placer's repeated click must not open the Elevator");
        helper.assertFalse(be.isPlacementClickEcho(other.getUUID(), placedAt + 4), "Another player opens it at once");
        helper.assertFalse(be.isPlacementClickEcho(owner.getUUID(), placedAt + 10), "The placer opens it after half a second");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void elevatorLaunchByATeammateCreditsTheTeam(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 3));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        FakePlayer teammate = playerNearMachine(helper, "mate" + id);
        setActiveProgression(teammate, id);
        openElevator(teammate, be);

        boolean accepted = ServerboundLaunchElevatorPacket.processOnServer(teammate, new ServerboundLaunchElevatorPacket(be.getBlockPos()));

        helper.assertTrue(accepted, "Launch from the open menu nearby should be accepted");
        helper.succeedWhen(() -> {
            helper.assertTrue(fake().isCompleted(id, elevatorKey(id)), "Milestone should be completed in the elevator's progression");
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 2, "Requirements should be consumed, left=" + be.countItems(Items.IRON_INGOT));
        });
    }

    @GameTest(template = PLATFORM)
    public static void elevatorCannotBeLaunchedRemotely(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        FakePlayer far = player(helper, "far" + id, new Vec3(2.5, 1, 40.5));
        openElevator(far, be);

        helper.assertFalse(ServerboundLaunchElevatorPacket.processOnServer(far, new ServerboundLaunchElevatorPacket(be.getBlockPos())),
                "Remote launch must be rejected");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 1, "Items must not be consumed");
            helper.assertFalse(fake().isCompleted(id, id), "Milestone must not be completed");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void elevatorLaunchRejectedWithoutOpenMenu(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));

        helper.assertFalse(ServerboundLaunchElevatorPacket.processOnServer(owner, new ServerboundLaunchElevatorPacket(be.getBlockPos())),
                "Launch without the menu open must be rejected");
        helper.assertTrue(be.countItems(Items.IRON_INGOT) == 1, "Items must not be consumed");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void elevatorKeepsItsItemsAndSendsNothingWhenTheMilestonesStageIsClosed(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        // Stage 2 while the progression only opened stage 1.
        be.setCachedMilestoneDetails(milestone(helper, id, 2, 2));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));

        MilestoneResult result = be.launch(owner);

        helper.assertTrue(result instanceof MilestoneResult.StageClosed closed && closed.stage() == 2, "Stage 2 is closed, got " + result);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 2, "Items must not be consumed for an unavailable milestone");
            helper.assertTrue(fake().receivedEvents(id).isEmpty(), "Nothing must be sent");
            helper.assertTrue(ProgressionEventOutbox.get(helper.getLevel().getServer()).pendingKeys(id).isEmpty(), "Nothing must wait in the outbox");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void elevatorKeepsItsItemsWhenAPrerequisiteIsMissing(GameTestHelper helper) {
        int id = GameTestIds.next();
        String prerequisite = elevatorKey(id) + "_pre";
        fake().putModelMilestone(prerequisite, 1);
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 2, 1, prerequisite));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));

        MilestoneResult result = be.launch(owner);

        helper.assertTrue(result instanceof MilestoneResult.MissingPrerequisites missing && missing.milestoneKeys().equals(List.of(prerequisite)),
                "The missing prerequisite is named, got " + result);
        helper.assertTrue(be.countItems(Items.IRON_INGOT) == 2, "Items must not be consumed");
        helper.assertTrue(ProgressionEventOutbox.get(helper.getLevel().getServer()).pendingKeys(id).isEmpty(), "Nothing must wait in the outbox");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void elevatorKeepsItsItemsForAMilestoneAlreadyDone(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 2));
        Progressions.recordCompletedKey(helper.getLevel().getServer(), id, elevatorKey(id));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));

        MilestoneResult result = be.launch(owner);

        helper.assertTrue(result == MilestoneResult.ALREADY_DONE, "The milestone is already done, got " + result);
        helper.assertTrue(be.countItems(Items.IRON_INGOT) == 2, "Items must not be consumed");
        helper.succeed();
    }

    // The in-memory website answers after 50 ms of wall time and the test server ticks as fast as it can, so 200 ticks
    // were sometimes shorter than the two round trips this test needs.
    @GameTest(template = PLATFORM, timeoutTicks = 2000)
    public static void elevatorDeliveryDuringAnOutageWaitsInTheOutbox(GameTestHelper helper) {
        int id = GameTestIds.next();
        MinecraftServer server = helper.getLevel().getServer();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        openElevator(owner, be);
        fake().setUnreachable(id, true);

        ServerboundLaunchElevatorPacket.processOnServer(owner, new ServerboundLaunchElevatorPacket(be.getBlockPos()));

        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(be.countItems(Items.IRON_INGOT) == 0, "The delivery is consumed whatever the website does");
                    helper.assertFalse(fake().isCompleted(id, elevatorKey(id)), "The website is down");
                    helper.assertTrue(ProgressionEventOutbox.get(server).pendingKeys(id).contains(elevatorKey(id)), "The event waits in the outbox");
                    fake().setUnreachable(id, false);
                    ProgressionEventSender.send(server, id);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(fake().isCompleted(id, elevatorKey(id)), "The waiting event is sent once the website is back");
                    helper.assertTrue(ProgressionEventOutbox.get(server).pendingKeys(id).isEmpty(), "An acknowledged event leaves the outbox");
                })
                .thenSucceed();
    }

    @GameTest(template = PLATFORM)
    public static void elevatorDoesNotLaunchTwice(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        openElevator(owner, be);

        ServerboundLaunchElevatorPacket packet = new ServerboundLaunchElevatorPacket(be.getBlockPos());
        ServerboundLaunchElevatorPacket.processOnServer(owner, packet);
        ServerboundLaunchElevatorPacket.processOnServer(owner, packet);
        helper.succeedWhen(() -> {
            long calls = fake().receivedEvents(id).size();
            helper.assertTrue(calls == 1, "Exactly one event expected, got " + calls);
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 4, "Requirements consumed once");
        });
    }

    @GameTest(template = PLATFORM)
    public static void elevatorRefusesToRelaunchACompletedMilestone(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        openElevator(owner, be);
        ServerboundLaunchElevatorPacket packet = new ServerboundLaunchElevatorPacket(be.getBlockPos());
        ServerboundLaunchElevatorPacket.processOnServer(owner, packet);

        helper.succeedWhen(() -> {
            // Same tick as the success: the follow-up refresh has not answered yet.
            ServerboundLaunchElevatorPacket.processOnServer(owner, packet);
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 4, "Requirements consumed once, left=" + be.countItems(Items.IRON_INGOT));
        });
    }

    // ---- Machines belong to the progression they were placed for (#18) ----------------------------------------

    @GameTest(template = PLATFORM)
    public static void placementLinksToThePlacersCurrentProgressionWithoutNetwork(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer placer = playerNearMachine(helper, "p" + id);
        // The website has never heard of this player: only the state synced earlier is available.
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, false));
        setActiveProgression(placer, id);

        placeMachine(helper, placer, ModBlocks.CRAFTER_BLOCK.get());

        CrafterBlockEntity be = (CrafterBlockEntity) helper.getBlockEntity(MACHINE);
        helper.assertTrue(be.linkedProgressionId() == id, "Crafter should be linked in the same tick, got " + be.linkedProgressionId());
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void placementIsRefusedWhileThePlacersProgressionIsUnknown(GameTestHelper helper) {
        FakePlayer placer = playerNearMachine(helper, "unsynced" + GameTestIds.next());
        BlockPos pos = helper.absolutePos(MACHINE);
        ItemStack stack = new ItemStack(ModBlocks.CRAFTER_BLOCK.get());
        placer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPlaceContext context = new BlockPlaceContext(placer, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos.below(), false));

        helper.assertTrue(ModBlocks.CRAFTER_BLOCK.get().getStateForPlacement(context) == null, "Crafter must not be placed unlinked");
        helper.assertTrue(ModBlocks.SPACE_ELEVATOR.get().getStateForPlacement(context) == null, "Elevator must not be placed unlinked");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void teamSwitchKeepsTheMachineOnItsProgression(GameTestHelper helper) {
        int id = GameTestIds.next();
        long teamProgression = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 10));
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        CrafterBlockEntity be = readyToCraft(helper, owner, id, recipeId);
        unlock(helper, id, id);
        // The player joins a team: the website now reports the team progression, where nothing is unlocked.
        fake().createProgression(teamProgression).linkPlayer(owner.getUUID(), teamProgression);

        Progressions.refreshPlayer(owner);

        helper.succeedWhen(() -> {
            helper.assertTrue(Progressions.activeProgressionOf(owner) == teamProgression, "Player should now be on the team progression");
            helper.assertTrue(be.linkedProgressionId() == id, "Crafter must stay on the progression it was placed for");
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).is(Items.STONE), "Crafter should keep crafting for its progression");
        });
    }

    /** A player whose website link is {@code oldTeam}, whose next team sync moves them to {@code newTeam}, while the website is down. */
    private static FakePlayer playerChangingTeamDuringAnOutage(GameTestHelper helper, String name, long oldTeam, long newTeam) {
        FakePlayer player = playerNearMachine(helper, name + newTeam);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, oldTeam);
        fake().createProgression(oldTeam).createProgression(newTeam).linkPlayer(player.getUUID(), oldTeam)
                .onTeamSync(player.getUUID(), newTeam).setUnreachable(player.getUUID(), true);
        return player;
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void failedRefreshAfterATeamChangeIsRetriedUntilTheWebsiteAnswers(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "mover", oldTeam, newTeam);

        // The team change itself is lost: only a resent team sync tells the website about it.
        PlayerRefreshRetries.afterTeamSync(player, ProgressionBackends.get().syncPlayerTeam(player.getUUID(), null, null, System.currentTimeMillis()));

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(Progressions.activeProgressionOf(player) == oldTeam, "A failed refresh must keep the last known progression");
            fake().setUnreachable(player.getUUID(), false);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(Progressions.activeProgressionOf(player) == newTeam, "The refresh should be retried once the website answers");
            helper.assertFalse(PlayerRefreshRetries.isScheduled(player.getUUID()), "The retry should stop once it succeeded");
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 500)
    public static void failedRefreshIsRetriedWithAGrowingDelay(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "patient", oldTeam, newTeam);

        Progressions.refreshPlayer(player);

        // 5 s then 10 s: the first call and two retries by tick 450 (four retries without backoff).
        helper.runAfterDelay(450, () -> {
            helper.assertValueEqual(fake().playerCalls(player.getUUID()), 3, "calls to the website for the player");
            fake().setUnreachable(player.getUUID(), false);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void playerRefreshIsNotRetriedAfterLogout(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "leaver", oldTeam, newTeam);
        Progressions.refreshPlayer(player);

        helper.runAfterDelay(20, () -> {
            player.disconnect();
            fake().setUnreachable(player.getUUID(), false);
        });

        helper.runAfterDelay(200, () -> {
            helper.assertValueEqual(fake().playerCalls(player.getUUID()), 1, "calls to the website for a player who logged out");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void refreshAnsweredForALoggedOutPlayerDropsTheirRetry(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "quitter", oldTeam, newTeam);
        Progressions.refreshPlayer(player);
        helper.assertTrue(PlayerRefreshRetries.isScheduled(player.getUUID()), "The failed refresh should schedule a retry");

        player.disconnect();
        Progressions.refreshPlayer(player);

        helper.assertFalse(PlayerRefreshRetries.isScheduled(player.getUUID()), "An answer for a player who left must drop their retry");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void aRefreshFromElsewhereKeepsTheRetryThatOwesATeamSync(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "targeter", oldTeam, newTeam);
        PlayerRefreshRetries.afterTeamSync(player, ProgressionBackends.get().syncPlayerTeam(player.getUUID(), null, null, System.currentTimeMillis()));

        // The website is back and another action (a target change) refreshes the player before the retry is due.
        fake().setUnreachable(player.getUUID(), false);
        Progressions.refreshPlayer(player);

        helper.succeedWhen(() -> helper.assertTrue(Progressions.activeProgressionOf(player) == newTeam,
                "The retry must still resend the team change the website never got"));
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void anOlderTeamSyncAnsweringLateDoesNotSettleANewerFailedOne(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "rejoiner", oldTeam, newTeam);
        CompletableFuture<Boolean> olderSync = new CompletableFuture<>();
        PlayerRefreshRetries.afterTeamSync(player, olderSync);
        PlayerRefreshRetries.afterTeamSync(player, ProgressionBackends.get().syncPlayerTeam(player.getUUID(), null, null, System.currentTimeMillis()));

        // The website is back; the sync sent first answers last and carried the team from before the change.
        fake().setUnreachable(player.getUUID(), false);
        olderSync.complete(true);

        helper.succeedWhen(() -> helper.assertTrue(Progressions.activeProgressionOf(player) == newTeam,
                "The newer team change must still be resent"));
    }

    @GameTest(template = PLATFORM)
    public static void teamSyncAnsweredForALoggedOutPlayerDropsTheirRetry(GameTestHelper helper) {
        long oldTeam = GameTestIds.next();
        long newTeam = GameTestIds.next();
        FakePlayer player = playerChangingTeamDuringAnOutage(helper, "kicked", oldTeam, newTeam);
        PlayerRefreshRetries.afterTeamSync(player, ProgressionBackends.get().syncPlayerTeam(player.getUUID(), null, null, System.currentTimeMillis()));
        helper.assertTrue(PlayerRefreshRetries.isScheduled(player.getUUID()), "The failed team sync should schedule a retry");

        player.disconnect();
        PlayerRefreshRetries.afterTeamSync(player, CompletableFuture.completedFuture(true));

        helper.assertFalse(PlayerRefreshRetries.isScheduled(player.getUUID()), "A team sync answered for a player who left must drop their retry");
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void retiredProgressionStopsTheCrafter(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        CrafterBlockEntity be = readyToCraft(helper, owner, id, recipeId);
        unlock(helper, id, id);
        openCrafter(owner, be);
        // Its team became empty and was soft-deleted on the website.
        fake().retire(id);

        Progressions.refreshProgression(helper.getLevel().getServer(), id);

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(Progressions.find(helper.getLevel().getServer(), id).orElseThrow().retired(), "Progression should be known as retired");
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).isEmpty(), "A retired progression's Crafter must not craft");
            helper.assertTrue(be.items().getStackInSlot(0).getCount() == 4, "Inputs must not be consumed");
            helper.assertFalse(ServerboundSelectRecipePacket.processOnServer(owner, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId))),
                    "Recipe selection must be rejected");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void retiredProgressionStopsTheElevator(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 1));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        openElevator(owner, be);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, true));

        ServerboundLaunchElevatorPacket.processOnServer(owner, new ServerboundLaunchElevatorPacket(be.getBlockPos()));

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 1, "Items must not be consumed");
            helper.assertTrue(fake().receivedEvents(id).isEmpty(), "The website must not be called");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void machineFromAnOlderSaveFetchesItsProgressionOnLoad(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 10));
        fake().createProgression(id).completeMilestone(id, id);
        helper.setBlock(MACHINE, ModBlocks.CRAFTER_BLOCK.get().defaultBlockState());
        CrafterBlockEntity be = (CrafterBlockEntity) helper.getBlockEntity(MACHINE);
        var registries = helper.getLevel().registryAccess();
        var tag = be.saveWithoutMetadata(registries);
        tag.putLong("linkedProgressionId", id);
        be.loadWithComponents(tag, registries);
        be.items().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        be.selectRecipe(recipeId);

        be.onLoad();

        helper.succeedWhen(() -> {
            helper.assertTrue(Progressions.find(helper.getLevel().getServer(), id).isPresent(), "Progression should be fetched");
            helper.assertTrue(be.items().getStackInSlot(CrafterBlockEntity.INPUT_SLOTS).is(Items.STONE), "Crafter should craft once its progression is known");
        });
    }

    // ---- Team ownership (D9): a machine serves only the team it was placed for ------------------------------------

    /** A player of a team of their own, which the server knows, standing next to the machine. */
    private static FakePlayer stranger(GameTestHelper helper, int id) {
        FakePlayer stranger = playerNearMachine(helper, "stranger" + id);
        long otherTeam = GameTestIds.next();
        knowProgression(helper, otherTeam);
        setActiveProgression(stranger, otherTeam);
        return stranger;
    }

    private static InteractionResult use(GameTestHelper helper, ServerPlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return helper.getBlockState(relative).useWithoutItem(helper.getLevel(), player,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotOpenTheElevator(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        FakePlayer stranger = stranger(helper, id);

        InteractionResult fromController = use(helper, stranger, MACHINE);
        InteractionResult fromPart = use(helper, stranger, MACHINE.above());

        helper.assertTrue(fromController == MachineProgressions.REFUSED, "Another team's player must not open the Elevator, got " + fromController);
        helper.assertTrue(fromPart == MachineProgressions.REFUSED, "Nor through its upper block, got " + fromPart);
        PlacedElevators.get(helper.getLevel().getServer()).remove(GlobalPos.of(helper.getLevel().dimension(), be.getBlockPos()));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotLaunchTheElevatorWithItsMaterials(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        be.setCachedMilestoneDetails(milestone(helper, id, 3));
        be.itemHandler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 5));
        FakePlayer stranger = stranger(helper, id);
        openElevator(stranger, be);

        boolean accepted = ServerboundLaunchElevatorPacket.processOnServer(stranger, new ServerboundLaunchElevatorPacket(be.getBlockPos()));

        helper.assertFalse(accepted, "Another team's launch must be refused");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(be.countItems(Items.IRON_INGOT) == 5, "The owners' materials must stay, left=" + be.countItems(Items.IRON_INGOT));
            helper.assertFalse(fake().isCompleted(id, elevatorKey(id)), "The owners' milestone must not be completed");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void elevatorStorageStaysClosedToAnotherTeam(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        SpaceElevatorBlockEntity be = placeElevator(helper, owner, id);
        FakePlayer stranger = stranger(helper, id);

        SpaceElevatorMenu theirs = openElevator(stranger, be);

        helper.assertFalse(theirs.stillValid(stranger), "Another team's player must not keep the Elevator's storage open");
        helper.assertTrue(openElevator(owner, be).stillValid(owner), "The owner keeps it open");
        PlacedElevators.get(helper.getLevel().getServer()).remove(GlobalPos.of(helper.getLevel().dimension(), be.getBlockPos()));
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotOpenTheCrafter(GameTestHelper helper) {
        int id = GameTestIds.next();
        placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        FakePlayer stranger = stranger(helper, id);

        InteractionResult fromController = use(helper, stranger, MACHINE);
        InteractionResult fromPart = use(helper, stranger, MACHINE.above());

        helper.assertTrue(fromController == MachineProgressions.REFUSED, "Another team's player must not open the Crafter, got " + fromController);
        helper.assertTrue(fromPart == MachineProgressions.REFUSED, "Nor through its upper block, got " + fromPart);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void crafterMenuStaysClosedToAnotherTeam(GameTestHelper helper) {
        int id = GameTestIds.next();
        FakePlayer owner = playerNearMachine(helper, "owner" + id);
        CrafterBlockEntity be = placeCrafter(helper, owner, id);
        FakePlayer stranger = stranger(helper, id);

        CrafterMenu theirs = openCrafter(stranger, be);

        helper.assertFalse(theirs.stillValid(stranger), "Another team's player must not keep the Crafter's slots open");
        helper.assertTrue(openCrafter(owner, be).stillValid(owner), "The owner keeps it open");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotSelectACrafterRecipe(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        unlock(helper, id, id);
        FakePlayer stranger = stranger(helper, id);
        openCrafter(stranger, be);

        boolean accepted = ServerboundSelectRecipePacket.processOnServer(stranger, new ServerboundSelectRecipePacket(be.getBlockPos(), Optional.of(recipeId)));

        helper.assertFalse(accepted, "Another team's selection must be refused");
        helper.assertTrue(be.selectedRecipeId() == null, "No recipe must be selected");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherTeamCannotPlaceACrafterRecipe(GameTestHelper helper) {
        int id = GameTestIds.next();
        ResourceLocation recipeId = registerRecipe(helper, id, recipe(id, 0, 20));
        CrafterBlockEntity be = placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        unlock(helper, id, id);
        FakePlayer stranger = stranger(helper, id);
        stranger.getInventory().setItem(5, new ItemStack(Items.COBBLESTONE, 10));
        openCrafter(stranger, be);

        boolean accepted = ServerboundPlaceRecipePacket.processOnServer(stranger, new ServerboundPlaceRecipePacket(be.getBlockPos(), recipeId));

        helper.assertFalse(accepted, "Another team's placement must be refused");
        helper.assertTrue(be.items().getStackInSlot(0).isEmpty(), "Nothing must enter the grid");
        helper.assertTrue(stranger.getInventory().countItem(Items.COBBLESTONE) == 10, "The stranger keeps their items");
        helper.succeed();
    }

    /** A player that keeps the chat messages it is sent, so a test can read the reason of a refusal. */
    private static final class ListeningPlayer extends FakePlayer {
        private final List<String> keys = new ArrayList<>();

        ListeningPlayer(GameTestHelper helper, String name) {
            super(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
            Vec3 at = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
            moveTo(at.x, at.y, at.z, 0, 0);
        }

        @Override
        public void sendSystemMessage(Component message) {
            if (message.getContents() instanceof TranslatableContents contents) {
                keys.add(contents.getKey());
            }
        }
    }

    @GameTest(template = PLATFORM)
    public static void aRefusedPlayerIsToldWhyInTheirLanguage(GameTestHelper helper) {
        int id = GameTestIds.next();
        placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        ListeningPlayer stranger = new ListeningPlayer(helper, "stranger" + id);
        long otherTeam = GameTestIds.next();
        knowProgression(helper, otherTeam);
        setActiveProgression(stranger, otherTeam);
        ListeningPlayer unsynced = new ListeningPlayer(helper, "unsynced" + id);

        use(helper, stranger, MACHINE);
        use(helper, unsynced, MACHINE);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(id, Set.of(), null, true));
        use(helper, stranger, MACHINE);

        helper.assertTrue(stranger.keys.equals(List.of("chat.arffornia.machine.other_team", "chat.arffornia.machine.retired")),
                "Another team is told so, then that the machine's team is gone, got " + stranger.keys);
        helper.assertTrue(unsynced.keys.equals(List.of("chat.arffornia.machine.player_loading")),
                "A player whose progression is not loaded yet is told to wait, got " + unsynced.keys);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aRefusedClickDoesNotUseTheHeldItemOnTheMachine(GameTestHelper helper) {
        int id = GameTestIds.next();
        placeCrafter(helper, playerNearMachine(helper, "owner" + id), id);
        FakePlayer stranger = stranger(helper, id);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE, 4));
        BlockPos machine = helper.absolutePos(MACHINE);

        InteractionResult result = stranger.gameMode.useItemOn(stranger, helper.getLevel(), stranger.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(machine), Direction.NORTH, machine, false));

        helper.assertTrue(result == MachineProgressions.REFUSED && result.consumesAction(),
                "The refusal must end the click before the held item is used, got " + result);
        helper.assertTrue(stranger.getMainHandItem().getCount() == 4, "The held block must not be used, left " + stranger.getMainHandItem().getCount());
        helper.assertBlockNotPresent(Blocks.COBBLESTONE, MACHINE.north());
        helper.succeed();
    }
}
