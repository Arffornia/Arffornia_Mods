package fr.thegostsniperfr.arffornia.gametest;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.multiblock.Materials;
import fr.thegostsniperfr.arffornia.recipe.RecipeResults;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** A recipe of another mod that throws when asked what it makes is passed over; the recipes around it still count. */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class FaultyRecipeGameTests {
    private static final String PLATFORM = "platform";

    private FaultyRecipeGameTests() {
    }

    private static final class ThrowingRecipe extends CustomRecipe {
        private ThrowingRecipe() {
            super(CraftingBookCategory.MISC);
        }

        @Override
        public ItemStack getResultItem(HolderLookup.Provider registries) {
            throw new IllegalStateException("broken on purpose");
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return true;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return RecipeSerializer.ARMOR_DYE;
        }
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("arffornia_test", name);
    }

    private static RecipeHolder<CraftingRecipe> throwing(String name) {
        return new RecipeHolder<>(id(name), new ThrowingRecipe());
    }

    private static RecipeHolder<CraftingRecipe> making(String name, Item result) {
        return new RecipeHolder<>(id(name), new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(result),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.STICK))));
    }

    @GameTest(template = PLATFORM)
    public static void aThrowingRecipeIsLeftOutOfWhatThePackMakes(GameTestHelper helper) {
        Set<Item> made = RecipeResults.madeBy(List.of(throwing("left_out"), making("diamond", Items.DIAMOND)), helper.getLevel().registryAccess());

        helper.assertTrue(made.equals(Set.of(Items.DIAMOND)), "only the diamond, got " + made);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aThrowingRecipeDoesNotHideHowABlockIsCrafted(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        RecipeManager recipes = new RecipeManager(registries);
        recipes.replaceRecipes(List.of(throwing("a_first"), making("elevator", ModBlocks.SPACE_ELEVATOR.get().asItem())));

        Optional<CraftingRecipe> found = Materials.recipe(recipes, registries, ModBlocks.SPACE_ELEVATOR.get());

        helper.assertTrue(found.isPresent(), "the Space Elevator's recipe is found past the throwing one");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aThrowingRecipeIsLoggedOnceWithItsId(GameTestHelper helper) {
        RecipeHolder<CraftingRecipe> faulty = throwing("logged_once");
        AtomicInteger lines = new AtomicInteger();
        AbstractAppender appender = new AbstractAppender("faulty_recipe", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                if (event.getMessage().getFormattedMessage().contains(faulty.id().toString())) {
                    lines.incrementAndGet();
                }
            }
        };
        appender.start();
        // The config in force, not the logger: Logger.addAppender would give it one of its own, which stops writing to the console.
        LoggerConfig log = ((Logger) LogManager.getLogger(Arffornia.LOGGER.getName())).get();
        log.addAppender(appender, null, null);

        try {
            for (int i = 0; i < 3; i++) {
                RecipeResults.of(faulty, helper.getLevel().registryAccess());
            }
        } finally {
            log.removeAppender(appender.getName());
            appender.stop();
        }

        helper.assertTrue(lines.get() == 1, "one line for three reads, got " + lines.get());
        helper.succeed();
    }
}
