package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.recipe.Padlock;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeChoice;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipePart;
import fr.thegostsniperfr.arffornia.recipe.choice.RecipeWay;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Two ways of making the same number of an item, one above the other, and what the second one saves. */
final class ChoiceCategory implements IRecipeCategory<RecipeChoice> {
    static final RecipeType<RecipeChoice> TYPE = RecipeType.create(Arffornia.MODID, "choice", RecipeChoice.class);

    private static final int WIDTH = 176;
    private static final int HEIGHT = 164;
    private static final int PAD = 6;
    private static final int ROW_Y = 18;
    private static final int ROW = 32;
    private static final int NAME = 11;
    private static final int PARTS_X = PAD + 26;
    private static final int OUTPUT_X = WIDTH - PAD - 17;
    private static final int ARROW_X = OUTPUT_X - 28;
    private static final int VERDICT_Y = ROW_Y + 2 * ROW + 4;
    private static final int LINE = 11;
    private static final int LINES = (HEIGHT - VERDICT_Y - 2) / LINE;
    private static final int PADLOCK = 11;
    private static final IDrawable SLOT_FRAME = new StructureCategory.SlotFrame();

    private final IDrawable icon;
    private final IDrawable arrow;
    private final Supplier<ChoicePages> pages;

    ChoiceCategory(IGuiHelper helper, Supplier<ChoicePages> pages) {
        this.icon = new TwoWays();
        this.arrow = helper.getRecipeArrow();
        this.pages = pages;
    }

    @Override
    public RecipeType<RecipeChoice> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.arffornia.choice");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public ResourceLocation getRegistryName(RecipeChoice choice) {
        return choice.other().recipe();
    }

    /** Only the result answers JEI's keys: the parts and machines have their own recipe pages, which these would bury. */
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeChoice choice, IFocusGroup focuses) {
        List<RecipeWay> ways = List.of(choice.usual(), choice.other());
        int made = choice.saving().made();
        for (int row = 0; row < ways.size(); row++) {
            int y = slotY(row);
            RecipeWay way = ways.get(row);
            ItemStack machine = ChoicePages.machine(way);
            if (!machine.isEmpty()) {
                slot(builder, RecipeIngredientRole.RENDER_ONLY, PAD + 1, y).addItemStack(machine);
            }
            List<RecipePart> parts = way.partsFor(made);
            for (int i = 0; i < parts.size(); i++) {
                RecipePart part = parts.get(i);
                IRecipeSlotBuilder slot = slot(builder, RecipeIngredientRole.RENDER_ONLY, PARTS_X + i * ArfKit.SLOT, y);
                if (part.isFluid()) {
                    slot.addIngredients(NeoForgeTypes.FLUID_STACK, ChoicePages.fluids(part)).setFluidRenderer(part.amount(), false, 16, 16);
                } else {
                    slot.addItemStacks(ChoicePages.stacks(part));
                }
            }
            slot(builder, RecipeIngredientRole.OUTPUT, OUTPUT_X, y).addItemStack(new ItemStack(choice.item(), made));
        }
    }

    private static int slotY(int row) {
        return ROW_Y + row * ROW + NAME + 1;
    }

    private static IRecipeSlotBuilder slot(IRecipeLayoutBuilder builder, RecipeIngredientRole role, int x, int y) {
        return builder.addSlot(role, x, y).setBackground(SLOT_FRAME, 0, 0);
    }

    @Override
    public void draw(RecipeChoice choice, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        ArfKit.panel(g, 0, 0, WIDTH, HEIGHT);
        Component title = Component.translatable("jei.arffornia.choice.part", choice.saving().made(), choice.item().getDefaultInstance().getHoverName());
        ArfKit.text(g, ArfKit.fit(title, ArfKit.Font.DISPLAY, ArfKit.TITLE, WIDTH - 2 * PAD), ArfKit.Font.DISPLAY, ArfKit.TITLE, PAD, 3, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        int second = choice.saving().isSameCost() ? ArfTokens.TEXT : ArfKit.GOLD;
        row(g, 0, choice, choice.usual(), ArfTokens.TEXT_MUTED);
        row(g, 1, choice, choice.other(), second);

        g.fill(PAD, VERDICT_Y - 3, WIDTH - PAD, VERDICT_Y - 2, ArfTokens.BORDER);
        List<List<FormattedText>> needs = ChoicePages.need(choice).stream().map(need -> wrap(need, WIDTH - 2 * PAD, 2)).toList();
        List<ChoicePages.Lock> locks = locks(choice);
        List<List<FormattedText>> requirements = locks.stream().map(lock -> wrap(lock.requirement(), WIDTH - 2 * PAD - PADLOCK, locks.size() > 1 ? 1 : 2)).toList();
        int room = LINES - Stream.concat(needs.stream(), requirements.stream()).mapToInt(List::size).sum();

        float y = VERDICT_Y;
        List<Component> verdict = ChoicePages.verdict(choice.saving());
        for (int i = 0; i < verdict.size(); i++) {
            List<FormattedText> said = wrap(verdict.get(i), WIDTH - 2 * PAD, Math.max(1, room - (verdict.size() - 1 - i)));
            room -= said.size();
            y += ArfKit.lines(g, said, ArfKit.CAPTION, LINE, PAD, y, i == 0 ? second : ArfTokens.TEXT);
        }
        for (List<FormattedText> need : needs) {
            y += ArfKit.lines(g, need, ArfKit.CAPTION, LINE, PAD, y, ArfTokens.TEXT);
        }
        for (int i = 0; i < locks.size(); i++) {
            boolean isOpen = locks.get(i).isOpen();
            Padlock.draw(g, PAD, Math.round(y) + 1, !isOpen);
            y += ArfKit.lines(g, requirements.get(i), ArfKit.CAPTION, LINE, PAD + PADLOCK, y, isOpen ? ArfTokens.TEXT_MUTED : ArfTokens.TEXT);
        }
    }

    /** The goal of the other way, and the one of the usual way while it is still closed. */
    private List<ChoicePages.Lock> locks(RecipeChoice choice) {
        return Stream.concat(pages.get().lock(choice.usual()).filter(lock -> !lock.isOpen()).stream(), pages.get().lock(choice.other()).stream()).distinct().toList();
    }

    private static List<FormattedText> wrap(Component text, int width, int lines) {
        String said = text.getString();
        List<FormattedText> wrapped = wrapAll(text, width);
        while (wrapped.size() > lines && said.contains(" ")) {
            said = said.substring(0, said.lastIndexOf(' '));
            wrapped = wrapAll(Component.translatable("gui.arffornia.ellipsis", said), width);
        }
        return wrapped.subList(0, Math.min(lines, wrapped.size()));
    }

    private static List<FormattedText> wrapAll(Component text, int width) {
        return ArfKit.wrap(text, ArfKit.Font.BODY, ArfKit.CAPTION, width, Integer.MAX_VALUE);
    }

    /** A closed padlock at the end of the line says which of the two ways is locked. */
    private void row(GuiGraphics g, int row, RecipeChoice choice, RecipeWay way, int color) {
        if (pages.get().lock(way).filter(lock -> !lock.isOpen()).isPresent()) {
            Padlock.draw(g, WIDTH - PAD - PADLOCK + 2, ROW_Y + row * ROW, true);
        }
        ArfKit.text(g, ArfKit.fit(pages.get().title(choice, way), ArfKit.Font.LABEL, ArfKit.CAPTION, WIDTH - 2 * PAD - PADLOCK), ArfKit.Font.LABEL, ArfKit.CAPTION, PAD, ROW_Y + row * ROW,
                color, TutorialPaint.Align.LEFT);
        arrow.draw(g, ARROW_X, slotY(row));
    }

    /** The tab's sign: two bars side by side, the second one shorter. */
    private static final class TwoWays implements IDrawable {
        @Override
        public int getWidth() {
            return 16;
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public void draw(GuiGraphics g, int x, int y) {
            g.fill(x + 2, y + 1, x + 7, y + 15, ArfKit.WELL);
            g.fill(x + 9, y + 6, x + 14, y + 15, ArfKit.WELL);
            g.fill(x + 3, y + 2, x + 6, y + 14, ArfKit.CONTROL_BORDER);
            g.fill(x + 10, y + 7, x + 13, y + 14, ArfTokens.ACCENT);
        }
    }
}
