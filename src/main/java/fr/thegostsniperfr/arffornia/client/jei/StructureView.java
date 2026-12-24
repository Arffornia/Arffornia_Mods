package fr.thegostsniperfr.arffornia.client.jei;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanView;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** The structure in 3D on its JEI page: drag to turn, scroll for the layers. */
final class StructureView implements IRecipeWidget, IJeiGuiEventListener {
    private static final float DEGREES_PER_PIXEL = 1.5F;
    private static final float YAW = 45;
    private static final float PITCH = 30;
    private static final float MARGIN = 6;

    private final MultiblockPlan plan;
    private final StructureCategory.Layers layers;
    private final ScreenRectangle area;
    private final PlanView view;

    StructureView(MultiblockPlan plan, StructureCategory.Layers layers, ScreenRectangle area) {
        this.plan = plan;
        this.layers = layers;
        this.area = area;
        view = new PlanView(plan, YAW, PITCH);
        view.margins(MARGIN, MARGIN);
    }

    @Override
    public ScreenPosition getPosition() {
        return area.position();
    }

    @Override
    public ScreenRectangle getArea() {
        return area;
    }

    @Override
    public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
        ArfKit.well(graphics, 0, 0, area.width(), area.height());
        view.showLayers(layers.shown);
        graphics.pose().pushPose();
        graphics.pose().translate(1, 1, 0);
        view.draw(graphics, area.width() - 2, area.height() - 2, 0);
        graphics.pose().popPose();
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        view.pick(mouseX - 1, mouseY - 1).ifPresent(block -> {
            tooltip.add(block.state().getBlock().getName());
            tooltip.addAll(plan.choice(block).lines());
        });
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return button == 0;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0) {
            return false;
        }
        view.turn((float) dragX * DEGREES_PER_PIXEL, (float) dragY * DEGREES_PER_PIXEL);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        layers.show(layers.shown + (int) Math.signum(scrollY));
        return true;
    }
}
