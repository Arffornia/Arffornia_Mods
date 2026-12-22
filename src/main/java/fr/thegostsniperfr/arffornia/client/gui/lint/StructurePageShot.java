package fr.thegostsniperfr.arffornia.client.gui.lint;

import fr.thegostsniperfr.arffornia.client.jei.ArfforniaJeiPlugin;
import fr.thegostsniperfr.arffornia.client.jei.StructureCategory;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.List;

/**
 * One structure page on JEI's grey, without JEI's own title bar and buttons: the lint judges only what we draw. Apart
 * from {@link GuiLintRun}, which every client loads, with or without JEI.
 */
final class StructurePageShot extends Screen {
    private static final int MARGIN = 6;
    private final IRecipeLayoutDrawable<MultiblockPlan> page;

    private StructurePageShot(IRecipeLayoutDrawable<MultiblockPlan> page) {
        super(Component.empty());
        this.page = page;
    }

    /** Finds the page as a player does, from JEI's uses of one of its blocks. */
    static void open(String id, ItemLike block) {
        var jei = ArfforniaJeiPlugin.RUNTIME;
        var focusFactory = jei.getJeiHelpers().getFocusFactory();
        var focuses = List.of(focusFactory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(block)));
        MultiblockPlan plan = jei.getRecipeManager().createRecipeLookup(StructureCategory.TYPE).limitFocus(focuses).get()
                .filter(candidate -> candidate.definition().id().getPath().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("JEI's uses of " + block + " do not lead to the structure page of " + id));
        Minecraft.getInstance().setScreen(new StructurePageShot(jei.getRecipeManager().createRecipeLayoutDrawable(
                jei.getRecipeManager().getRecipeCategory(StructureCategory.TYPE), plan, focusFactory.getEmptyFocusGroup()).orElseThrow()));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        var size = page.getRect();
        int x = (width - size.getWidth()) / 2;
        int y = (height - size.getHeight()) / 2;
        graphics.fill(x - MARGIN, y - MARGIN, x + size.getWidth() + MARGIN, y + size.getHeight() + MARGIN, 0xFFC6C6C6);
        page.setPosition(x, y);
        page.drawRecipe(graphics, mouseX, mouseY);
    }
}
