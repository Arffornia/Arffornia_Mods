package fr.thegostsniperfr.arffornia.client.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoices;
import fr.thegostsniperfr.arffornia.scene.ChoiceScene;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCursorPosCallback;

import java.util.List;

/** Opens the JEI page a {@link ChoiceScene} shot asks for. */
final class ChoiceShots {
    /** The badge of a crafting page alone on its page, in GUI pixels from the middle and the top of the screen. */
    private static final double BADGE_X = 32;
    private static final double BADGE_Y = 160;

    private ChoiceShots() {
    }

    /** Tells the game itself: GLFW does not move the cursor of a window without focus, as under xvfb. */
    private static void pointAt(double x, double y) {
        long window = Minecraft.getInstance().getWindow().getWindow();
        GLFWCursorPosCallback game = GLFW.glfwSetCursorPosCallback(window, null);
        GLFW.glfwSetCursorPosCallback(window, game);
        game.invoke(window, x, y);
    }

    static void open(IJeiRuntime jei, ChoiceScene.Page page) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(page.item()));
        IFocus<ItemStack> focus = jei.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(item));
        switch (page.kind()) {
            case RECIPE -> {
                pointAt(0, 0);
                jei.getRecipesGui().show(focus);
            }
            case HOVER -> {
                jei.getRecipesGui().show(focus);
                Minecraft mc = Minecraft.getInstance();
                double scale = mc.getWindow().getGuiScale();
                pointAt(mc.getWindow().getScreenWidth() / 2.0 + BADGE_X * scale, BADGE_Y * scale);
            }
            case MACHINE -> {
                var level = Minecraft.getInstance().level;
                show(jei, RecipeChoices.of(item, level.getRecipeManager(), level.registryAccess()).getLast().other().runBy(), focus);
            }
            case COMPARE -> show(jei, ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "choice"), focus);
        }
    }

    private static void show(IJeiRuntime jei, ResourceLocation page, IFocus<ItemStack> focus) {
        show(jei, jei.getRecipeManager().getRecipeType(page).orElseThrow(), focus);
    }

    private static <T> void show(IJeiRuntime jei, RecipeType<T> type, IFocus<ItemStack> focus) {
        List<T> recipes = jei.getRecipeManager().createRecipeLookup(type).limitFocus(List.of(focus)).get().toList();
        if (recipes.isEmpty()) {
            throw new IllegalStateException("JEI has no " + type.getUid() + " page for " + focus.getTypedValue().getIngredient());
        }
        jei.getRecipesGui().showRecipes(jei.getRecipeManager().getRecipeCategory(type), recipes, List.of(focus));
    }
}
