package fr.thegostsniperfr.arffornia.gametest;

import com.mojang.authlib.GameProfile;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.assembler.AssemblerBlockEntity;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.CRAFT_TICKS;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.INPUT_PORT;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.at;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.capability;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.fillTar;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.fromTag;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.inputCount;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.insert;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.output;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.powered;
import static fr.thegostsniperfr.arffornia.gametest.AssemblerGameTests.succeedWhenMade;

/** An Assembler locked on one recipe never spends its parts on another one, however slowly the parts arrive. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class AssemblerRecipeLockGameTests {
    private static final String PLATFORM = "platform";
    /** Longer than a whole craft: an unlocked Assembler would have made the smaller part by then. */
    private static final int LATE = CRAFT_TICKS + 40;
    private static final int TIMEOUT = LATE + CRAFT_TICKS * 2;
    private static final BlockPos HOPPER = INPUT_PORT.above();

    private AssemblerRecipeLockGameTests() {
    }

    private static List<ResourceLocation> recipes(GameTestHelper helper) {
        return MachineRecipe.allOf(helper.getLevel().getRecipeManager(), MachineTypes.ASSEMBLER.id()).stream().map(RecipeHolder::id).toList();
    }

    private static ResourceLocation id(String recipe) {
        return ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "assembler/" + recipe);
    }

    private static int button(GameTestHelper helper, ResourceLocation recipe) {
        int place = recipes(helper).indexOf(recipe);
        helper.assertTrue(place >= 0, recipe + " should be an Assembler recipe");
        return MachineMenu.SET_RECIPE + 1 + place;
    }

    /** Two named profiles for the whole class: every fake player keeps its advancements until the server stops. */
    private static FakePlayer player(GameTestHelper helper, String name, long progression) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        BlockPos near = helper.absolutePos(at(INPUT_PORT));
        player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() - 1.5, 0, 0);
        player.setData(ModAttachments.ACTIVE_PROGRESSION, progression);
        return player;
    }

    private static MachineMenu open(FakePlayer player, AssemblerBlockEntity machine) {
        MachineMenu menu = new MachineMenu(1, player.getInventory(), machine);
        player.containerMenu = menu;
        return menu;
    }

    private static AssemblerBlockEntity locked(GameTestHelper helper, String recipe) {
        AssemblerBlockEntity machine = powered(helper);
        FakePlayer owner = player(helper, "lock_owner", machine.linkedProgressionId());
        helper.assertTrue(open(owner, machine).clickMenuButton(owner, button(helper, id(recipe))), "The owner should lock " + recipe);
        return machine;
    }

    /** Puts {@code early} in at once and {@code late} only after a whole craft went by; expects {@code made} and nothing else. */
    private static void arrivesInTwoGoes(GameTestHelper helper, AssemblerBlockEntity machine, Item made, List<ItemStack> early, ItemStack... late) {
        insert(helper, at(INPUT_PORT), early.toArray(ItemStack[]::new));
        helper.runAfterDelay(LATE, () -> {
            helper.assertTrue(output(machine).isEmpty(), "Nothing should be made of the first parts, got " + output(machine));
            early.forEach(stack -> helper.assertTrue(inputCount(machine, stack.getItem()) == stack.getCount(), "Every " + stack + " should still be there"));
            insert(helper, at(INPUT_PORT), late);
            succeedWhenMade(helper, machine, new ItemStack(made));
        });
    }

    // ---- the conflicts found on the real recipes ---------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void lockedOnAPressurisedFrameItNeverMakesACrusherJaw(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "pressure_frame");

        arrivesInTwoGoes(helper, machine, ModItems.PRESSURE_FRAME.get(),
                List.of(new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3), new ItemStack(ModItems.GUNMETAL_INGOT.get())), new ItemStack(ModItems.POLYMER_PLATE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void lockedOnAMachineCorePackItNeverMakesAnIronSheet(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "machine_core_pack");

        arrivesInTwoGoes(helper, machine, ModItems.MACHINE_CORE_PACK.get(), List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(ModItems.WAXED_WIRE.get(), 4)),
                new ItemStack(ModItems.DRIVE_CORE.get(), 2), new ItemStack(ModItems.STEEL_GEAR.get()));
    }

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void lockedOnAnEnergyLatticeItNeverMakesAPolymerPlate(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "energy_lattice");
        fillTar(helper, 1_000);

        arrivesInTwoGoes(helper, machine, ModItems.ENERGY_LATTICE.get(), List.of(new ItemStack(Items.PAPER, 4)),
                new ItemStack(ModItems.OSMIUM_LATTICE.get(), 2), new ItemStack(Items.COPPER_INGOT, 4), new ItemStack(fromTag("c:ingots/zinc"), 2));
    }

    // ---- automation --------------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void aHopperThatBringsThePlatesLastStillGetsItsPressurisedFrame(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "pressure_frame");
        helper.setBlock(at(HOPPER), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity hopper = (HopperBlockEntity) helper.getBlockEntity(at(HOPPER));
        hopper.setItem(0, new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3));
        hopper.setItem(1, new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        helper.runAfterDelay(LATE, () -> {
            helper.assertTrue(hopper.isEmpty() && output(machine).isEmpty(), "The hopper should be empty and nothing made, got " + output(machine));
            hopper.setItem(0, new ItemStack(ModItems.POLYMER_PLATE.get(), 2));
            succeedWhenMade(helper, machine, new ItemStack(ModItems.PRESSURE_FRAME.get()));
        });
    }

    @GameTest(template = PLATFORM)
    public static void aLockedAssemblerKeepsASlotForEachPartAndRefusesTheOthers(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "pressure_frame");
        IItemHandler port = capability(helper, Capabilities.ItemHandler.BLOCK, at(INPUT_PORT));

        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 64));
        ItemStack rest = new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 64);
        for (int slot = 0; slot < port.getSlots(); slot++) {
            rest = port.insertItem(slot, rest, false);
        }
        ItemStack stranger = port.insertItem(1, new ItemStack(Items.IRON_INGOT), false);

        helper.assertTrue(rest.getCount() == 64 && inputCount(machine, ModItems.CRUCIBLE_STEEL_INGOT.get()) == 64,
                "Steel should fill one slot and leave the others to the plates and the bronze, refused " + rest);
        helper.assertTrue(stranger.getCount() == 1, "Iron has no part in a pressurised frame");
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.POLYMER_PLATE.get(), 2), new ItemStack(ModItems.GUNMETAL_INGOT.get()));
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void aLeftoverTheRecipeDoesNotUseIsNamedInsteadOfAnEndlessWait(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        insert(helper, at(INPUT_PORT), new ItemStack(Items.PAPER));
        machine.selectRecipe(id("pressure_frame"));

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(machine.status() == MachineStatus.EXTRA_ITEMS, "The screen should say to take the paper out, got " + machine.status());
            helper.succeed();
        });
    }

    // ---- the lock itself ---------------------------------------------------------------------------------------------

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void theLockHoldsAfterARestart(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "pressure_frame");
        CompoundTag saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        machine.selectRecipe(null);

        machine.loadWithComponents(saved, helper.getLevel().registryAccess());

        arrivesInTwoGoes(helper, machine, ModItems.PRESSURE_FRAME.get(),
                List.of(new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 3), new ItemStack(ModItems.GUNMETAL_INGOT.get())), new ItemStack(ModItems.POLYMER_PLATE.get(), 2));
    }

    @GameTest(template = PLATFORM, timeoutTicks = TIMEOUT)
    public static void oneClickClearsTheLockAndTheSmallerPartIsMadeAgain(GameTestHelper helper) {
        AssemblerBlockEntity machine = locked(helper, "pressure_frame");
        FakePlayer owner = player(helper, "lock_owner", machine.linkedProgressionId());
        MachineMenu menu = open(owner, machine);
        insert(helper, at(INPUT_PORT), new ItemStack(ModItems.CRUCIBLE_STEEL_INGOT.get(), 2), new ItemStack(ModItems.GUNMETAL_INGOT.get()));

        helper.assertTrue(menu.clickMenuButton(owner, MachineMenu.SET_RECIPE), "The first button clears the lock");

        helper.assertTrue(machine.selectedRecipeId() == null, "No recipe should be locked, got " + machine.selectedRecipeId());
        succeedWhenMade(helper, machine, new ItemStack(ModItems.CRUSHER_JAW.get()));
    }

    @GameTest(template = PLATFORM)
    public static void twoPlayersAtTheSameScreenSeeTheSameLock(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        FakePlayer first = player(helper, "lock_owner", machine.linkedProgressionId());
        FakePlayer second = player(helper, "lock_mate", machine.linkedProgressionId());
        MachineMenu firstMenu = open(first, machine);
        MachineMenu secondMenu = open(second, machine);
        int frame = button(helper, id("pressure_frame"));

        firstMenu.clickMenuButton(first, frame);
        int seenBySecond = secondMenu.data().get(MachineData.RECIPE);
        secondMenu.clickMenuButton(second, MachineMenu.SET_RECIPE);
        int seenByFirst = firstMenu.data().get(MachineData.RECIPE);

        helper.assertTrue(seenBySecond == frame - MachineMenu.SET_RECIPE, "The second player should see the frame, got " + seenBySecond);
        helper.assertTrue(seenByFirst == 0, "The first player should see the lock gone, got " + seenByFirst);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aStrangerAFarOwnerAClosedMenuAndAnUnknownRecipeCannotLockIt(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        int otherTeam = GameTestIds.next();
        ProgressionBackends.fake().createProgression(otherTeam);
        Progressions.store(helper.getLevel().getServer(), new ProgressionSnapshot(otherTeam, Set.of(), null, false));
        FakePlayer owner = player(helper, "lock_owner", machine.linkedProgressionId());
        MachineMenu menu = open(owner, machine);
        FakePlayer stranger = player(helper, "lock_mate", otherTeam);
        MachineMenu strangerMenu = open(stranger, machine);
        int frame = button(helper, id("pressure_frame"));

        boolean isTaken = strangerMenu.clickMenuButton(stranger, frame) | menu.clickMenuButton(owner, MachineMenu.SET_RECIPE + 1 + recipes(helper).size())
                | new MachineMenu(1, owner.getInventory(), machine).clickMenuButton(owner, frame) | menu.clickMenuButton(owner, Integer.MAX_VALUE);
        owner.moveTo(owner.getX(), owner.getY(), owner.getZ() - 12, 0, 0);
        isTaken |= menu.clickMenuButton(owner, frame);

        helper.assertTrue(!isTaken && machine.selectedRecipeId() == null, "Every click should be refused, locked on " + machine.selectedRecipeId());
        helper.succeed();
    }

    /** Own batch: it adds a recipe, which moves the places the other tests click on. */
    @GameTest(template = PLATFORM, batch = "assembler_staged_lock")
    public static void aRecipeTheTeamHasNotUnlockedCannotBeLocked(GameTestHelper helper) {
        AssemblerBlockEntity machine = powered(helper);
        FakePlayer owner = player(helper, "lock_owner", machine.linkedProgressionId());
        ResourceLocation staged = id("lock_test_" + GameTestIds.next());
        RecipeManager manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> before = List.copyOf(manager.getRecipes());
        List<RecipeHolder<?>> with = new ArrayList<>(before);
        with.add(new RecipeHolder<>(staged, new MachineRecipe(MachineTypes.ASSEMBLER.id(), Optional.of("lock_test/never"),
                List.of(SizedIngredient.of(Items.DIRT, 1)), List.of(new ItemStack(Items.DIAMOND)), 0, 20)));
        manager.replaceRecipes(with);

        boolean isTaken = open(owner, machine).clickMenuButton(owner, button(helper, staged));
        machine.selectRecipe(staged);
        manager.replaceRecipes(before);
        int gone = machine.data().get(MachineData.RECIPE);

        helper.assertTrue(!isTaken, "A recipe behind a goal cannot be locked before that goal");
        helper.assertTrue(gone == MachineData.UNKNOWN_RECIPE, "The screen should say the locked recipe is gone, got " + gone);
        helper.succeed();
    }
}
