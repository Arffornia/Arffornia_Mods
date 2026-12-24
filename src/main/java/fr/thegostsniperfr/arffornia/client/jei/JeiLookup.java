package fr.thegostsniperfr.arffornia.client.jei;

import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.recipe.AcceleratorRecipe;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Opens JEI from Arffornia's own screens, and lends them its recipe cards; does nothing without JEI. */
public final class JeiLookup {
    private JeiLookup() {
    }

    private static boolean isHere() {
        return ModList.get().isLoaded("jei");
    }

    /** Shows how to make {@code stack}. */
    public static void recipe(ItemStack stack) {
        if (!stack.isEmpty() && isHere()) {
            Jei.show(RecipeIngredientRole.OUTPUT, List.of(stack));
        }
    }

    /** Shows everything made from one of {@code stacks}. */
    public static void uses(List<ItemStack> stacks) {
        if (!stacks.isEmpty() && isHere()) {
            Jei.show(RecipeIngredientRole.INPUT, stacks);
        }
    }

    /** JEI's card of each recipe of the machine, in JEI's order; empty without JEI or before it has started. */
    public static List<RecipeCard> cards(ResourceLocation machine) {
        return isHere() ? Jei.cards(machine) : List.of();
    }

    /** What the recipes of the machine give. */
    public static List<ItemStack> products(ResourceLocation machine) {
        return isHere() ? Jei.recipes(machine).flatMap(found -> found.results().stream()).toList() : List.of();
    }

    /** Touches JEI's classes, so it loads only with JEI. */
    private static final class Jei {
        private record Found<R>(IRecipeCategory<R> category, R recipe, List<ItemStack> results) {
            private Optional<RecipeCard> card(IRecipeManager recipes, IFocusFactory focuses) {
                return recipes.createRecipeLayoutDrawable(category, recipe, focuses.getEmptyFocusGroup()).map(Card::new);
            }
        }

        private static void show(RecipeIngredientRole role, List<ItemStack> stacks) {
            IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
            if (jei != null) {
                IFocusFactory focuses = jei.getJeiHelpers().getFocusFactory();
                jei.getRecipesGui().show(stacks.stream().<IFocus<?>>map(stack -> focuses.createFocus(role, VanillaTypes.ITEM_STACK, stack)).toList());
            }
        }

        private static List<RecipeCard> cards(ResourceLocation machine) {
            IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
            return jei == null ? List.of() : recipes(machine).flatMap(found -> found.card(jei.getRecipeManager(), jei.getJeiHelpers().getFocusFactory()).stream()).toList();
        }

        /** The Injector runs every recipe of the ring, a detector those that end in it. */
        private static Stream<Found<?>> recipes(ResourceLocation machine) {
            IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
            if (jei == null) {
                return Stream.empty();
            }
            IRecipeManager recipes = jei.getRecipeManager();
            List<Found<?>> found = new ArrayList<>();
            RecipeType<RecipeHolder<MachineRecipe>> own = RecipeType.createRecipeHolderType(machine);
            if (recipes.getRecipeType(machine).isPresent()) {
                recipes.createRecipeLookup(own).get().forEach(holder -> found.add(new Found<>(recipes.getRecipeCategory(own), holder, holder.value().results())));
            }
            boolean isInjector = machine.equals(BuiltInRegistries.BLOCK.getKey(ModBlocks.PARTICLE_INJECTOR.get()));
            recipes.createRecipeLookup(AcceleratorRecipeCategory.TYPE).get().filter(holder -> isInjector || holder.value().detector().equals(machine))
                    .forEach(holder -> found.add(new Found<RecipeHolder<AcceleratorRecipe>>(recipes.getRecipeCategory(AcceleratorRecipeCategory.TYPE), holder, holder.value().results())));
            return found.stream();
        }

        private record Card(IRecipeLayoutDrawable<?> layout) implements RecipeCard {
            @Override
            public int width() {
                return layout.getRectWithBorder().getWidth();
            }

            @Override
            public int height() {
                return layout.getRectWithBorder().getHeight();
            }

            @Override
            public void moveTo(int x, int y) {
                Rect2i inner = layout.getRect();
                Rect2i outer = layout.getRectWithBorder();
                layout.setPosition(x + inner.getX() - outer.getX(), y + inner.getY() - outer.getY());
            }

            @Override
            public void tick() {
                layout.tick();
            }

            @Override
            public void draw(GuiGraphics g, int mouseX, int mouseY) {
                layout.drawRecipe(g, mouseX, mouseY);
            }

            @Override
            public void drawOver(GuiGraphics g, int mouseX, int mouseY) {
                layout.drawOverlays(g, mouseX, mouseY);
            }

            private Optional<ITypedIngredient<?>> under(double mouseX, double mouseY) {
                return layout.getSlotUnderMouse(mouseX, mouseY).flatMap(found -> found.slot().getDisplayedIngredient());
            }

            private static <T> void show(RecipeIngredientRole role, ITypedIngredient<T> ingredient) {
                IJeiRuntime jei = ArfforniaJeiPlugin.RUNTIME;
                jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(role, ingredient));
            }

            @Override
            public boolean click(double mouseX, double mouseY, int button) {
                Optional<ITypedIngredient<?>> under = button > 1 ? Optional.empty() : under(mouseX, mouseY);
                under.ifPresent(ingredient -> show(button == 0 ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT, ingredient));
                return under.isPresent();
            }

            @Override
            public boolean key(int key, int scan, double mouseX, double mouseY) {
                var keys = ArfforniaJeiPlugin.RUNTIME.getKeyMappings();
                InputConstants.Key pressed = InputConstants.getKey(key, scan);
                boolean isRecipe = keys.getShowRecipe().isActiveAndMatches(pressed);
                if (!isRecipe && !keys.getShowUses().isActiveAndMatches(pressed)) {
                    return false;
                }
                Optional<ITypedIngredient<?>> under = under(mouseX, mouseY);
                under.ifPresent(ingredient -> show(isRecipe ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT, ingredient));
                return under.isPresent();
            }
        }
    }
}
