package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialGuide;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import fr.thegostsniperfr.arffornia.multiblock.PartChoice;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * How to build a multiblock: a 3D view to turn, a layer slider and the blocks to gather. Every block of the structure
 * leads here through JEI's uses key, and its controller through the recipe key too.
 */
public class StructureCategory implements IRecipeCategory<MultiblockPlan> {
    public static final RecipeType<MultiblockPlan> TYPE = RecipeType.create(Arffornia.MODID, "structure", MultiblockPlan.class);

    static final int VIEW_SIZE = 95;
    private static final int WIDTH = 180;
    private static final int HEIGHT = 148;
    private static final int VIEW_Y = 21;
    private static final int SLIDER_X = VIEW_SIZE + 3;
    private static final int SLIDER_WIDTH = 9;
    private static final int LIST_X = 122;
    private static final int COLUMNS = 3;
    private static final int SLOT = 18;
    private static final int BUTTON_WIDTH = WIDTH - LIST_X;
    private static final int BUTTON_HEIGHT = 16;
    private static final int BUTTON_Y = VIEW_Y + VIEW_SIZE - BUTTON_HEIGHT;
    private static final int WRENCH_Y = BUTTON_Y - SLOT - 4;
    private static final int TEXT = 0xFF404040;
    private static final ResourceLocation BUTTON = ResourceLocation.withDefaultNamespace("widget/button");
    private static final ResourceLocation BUTTON_HOVERED = ResourceLocation.withDefaultNamespace("widget/button_highlighted");

    private final IDrawable icon;

    public StructureCategory(IGuiHelper helper) {
        icon = helper.createDrawableIngredient(VanillaTypes.ITEM_STACK, new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()));
    }

    @Override
    public RecipeType<MultiblockPlan> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.arffornia.structure");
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
    public ResourceLocation getRegistryName(MultiblockPlan plan) {
        return plan.definition().id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, MultiblockPlan plan, IFocusGroup focuses) {
        Map<Block, Integer> counts = plan.counts();
        int index = 0;
        for (Map.Entry<Block, Integer> entry : counts.entrySet()) {
            Block block = entry.getKey();
            builder.addSlot(RecipeIngredientRole.INPUT, LIST_X + 1 + index % COLUMNS * SLOT, VIEW_Y + 1 + index / COLUMNS * SLOT)
                    .setStandardSlotBackground()
                    .addItemStack(new ItemStack(block, entry.getValue()))
                    .addRichTooltipCallback((slot, tooltip) -> tooltip.addAll(choices(plan, block)));
            index++;
        }
        builder.addSlot(RecipeIngredientRole.CATALYST, LIST_X + 1, WRENCH_Y + 1).setStandardSlotBackground()
                .addItemStack(new ItemStack(ModItems.WRENCH.get()))
                .addRichTooltipCallback((slot, tooltip) -> tooltip.add(Component.translatable("jei.arffornia.structure.wrench")));
        plan.accepted().stream().filter(block -> !counts.containsKey(block))
                .forEach(block -> builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStack(new ItemStack(block)));
        builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStack(new ItemStack(plan.definition().trigger()));
    }

    /** What may stand in for {@code block} or where else it may go, with the layers when only some allow it. */
    private static List<Component> choices(MultiblockPlan plan, Block block) {
        TreeSet<Integer> all = new TreeSet<>();
        TreeSet<Integer> open = new TreeSet<>();
        PartChoice found = PartChoice.FIXED;
        for (var placement : plan.blocks()) {
            if (placement.state().is(block)) {
                all.add(placement.pos().getY() + 1);
                PartChoice choice = plan.choice(placement);
                if (!choice.isFixed()) {
                    open.add(placement.pos().getY() + 1);
                    found = choice;
                }
            }
        }
        if (open.equals(all)) {
            return found.lines();
        }
        return found.lines().stream().<Component>map(line -> Component.translatable("jei.arffornia.structure.on_layer", open.first(), line)).toList();
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, MultiblockPlan plan, IFocusGroup focuses) {
        Layers layers = new Layers(plan.height());
        if (ModList.get().isLoaded("guideme")) {
            StructureView view = new StructureView(plan, layers, new ScreenRectangle(0, VIEW_Y, VIEW_SIZE, VIEW_SIZE));
            builder.addWidget(view);
            builder.addGuiEventListener(view);
            GuideButton button = new GuideButton(plan);
            builder.addWidget(button);
            builder.addGuiEventListener(button);
        }
        LayerSlider slider = new LayerSlider(layers);
        builder.addWidget(slider);
        builder.addGuiEventListener(slider);
    }

    @Override
    public void draw(MultiblockPlan plan, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        graphics.drawString(font, plan.definition().master().getName(), 0, 0, TEXT, false);
        Component size = plan.definition().shape().sizes().orElseGet(() -> Component.translatable("jei.arffornia.structure.size",
                plan.span(Direction.Axis.X), plan.height(), plan.span(Direction.Axis.Z)));
        graphics.drawString(font, size, 0, 10, TEXT, false);
        graphics.drawWordWrap(font, Component.translatable("jei.arffornia.structure.last_step", plan.definition().trigger().getName()), 0,
                HEIGHT - 2 * font.lineHeight, WIDTH, TEXT);
    }

    /** How many layers the page shows, counted from the ground: a builder sees what the world looks like at that point. */
    static final class Layers {
        final int count;
        int shown;

        Layers(int count) {
            this.count = count;
            this.shown = count;
        }

        void show(int layers) {
            shown = Math.clamp(layers, 1, count);
        }
    }

    private static final class LayerSlider implements IRecipeWidget, IJeiGuiEventListener {
        private static final int KNOB = 8;

        private final Layers layers;

        private LayerSlider(Layers layers) {
            this.layers = layers;
        }

        @Override
        public ScreenPosition getPosition() {
            return new ScreenPosition(SLIDER_X, VIEW_Y);
        }

        @Override
        public ScreenRectangle getArea() {
            return new ScreenRectangle(SLIDER_X, VIEW_Y, SLIDER_WIDTH, VIEW_SIZE);
        }

        private int knobY(int layer) {
            return layers.count == 1 ? 0 : (VIEW_SIZE - KNOB) * (layers.count - layer) / (layers.count - 1);
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            graphics.fill(SLIDER_WIDTH / 2, KNOB / 2, SLIDER_WIDTH / 2 + 1, VIEW_SIZE - KNOB / 2, TEXT);
            for (int layer = 1; layer <= layers.count; layer++) {
                int y = knobY(layer) + KNOB / 2;
                graphics.fill(2, y, SLIDER_WIDTH - 2, y + 1, TEXT);
            }
            boolean hovered = mouseX >= 0 && mouseX < SLIDER_WIDTH && mouseY >= 0 && mouseY < VIEW_SIZE;
            graphics.blitSprite(hovered ? BUTTON_HOVERED : BUTTON, 0, knobY(layers.shown), SLIDER_WIDTH, KNOB);
            Component label = Component.translatable("jei.arffornia.structure.layer", layers.shown, layers.count);
            Font font = Minecraft.getInstance().font;
            graphics.drawString(font, label, (VIEW_SIZE - font.width(label)) / 2 - SLIDER_X, VIEW_SIZE + 3, TEXT, false);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
            if (mouseX >= 0 && mouseX < SLIDER_WIDTH && mouseY >= 0 && mouseY < VIEW_SIZE) {
                tooltip.add(Component.translatable("jei.arffornia.structure.slider"));
            }
        }

        private boolean moveTo(double mouseY) {
            double fromBottom = 1 - Math.clamp((mouseY - KNOB / 2.0) / (VIEW_SIZE - KNOB), 0, 1);
            layers.show(1 + (int) Math.round(fromBottom * (layers.count - 1)));
            return true;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return button == 0 && moveTo(mouseY);
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            return button == 0 && moveTo(mouseY);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            layers.show(layers.shown + (int) Math.signum(scrollY));
            return true;
        }
    }

    private static final class GuideButton implements IRecipeWidget, IJeiGuiEventListener {
        private final MultiblockPlan plan;

        private GuideButton(MultiblockPlan plan) {
            this.plan = plan;
        }

        @Override
        public ScreenPosition getPosition() {
            return new ScreenPosition(LIST_X, BUTTON_Y);
        }

        @Override
        public ScreenRectangle getArea() {
            return new ScreenRectangle(LIST_X, BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT);
        }

        private static boolean isOver(double mouseX, double mouseY) {
            return mouseX >= 0 && mouseX < BUTTON_WIDTH && mouseY >= 0 && mouseY < BUTTON_HEIGHT;
        }

        @Override
        public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
            graphics.blitSprite(isOver(mouseX, mouseY) ? BUTTON_HOVERED : BUTTON, 0, 0, BUTTON_WIDTH, BUTTON_HEIGHT);
            graphics.drawCenteredString(Minecraft.getInstance().font, Component.translatable("jei.arffornia.structure.guide"),
                    BUTTON_WIDTH / 2, (BUTTON_HEIGHT - 8) / 2, 0xFFFFFFFF);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
            if (isOver(mouseX, mouseY)) {
                List<Component> lines = new ArrayList<>();
                lines.add(Component.translatable("jei.arffornia.structure.guide.open"));
                lines.add(Component.translatable("jei.arffornia.structure.guide.item"));
                tooltip.addAll(lines);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            TutorialGuide.open("multiblocks/" + plan.definition().id().getPath() + ".md");
            return true;
        }
    }
}
