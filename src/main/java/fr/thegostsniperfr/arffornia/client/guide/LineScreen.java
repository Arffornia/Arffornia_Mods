package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.multiblock.PartNames;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanView;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.FirstLine;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The whole first line in one picture, a Smelter that feeds an Assembler, with the height of each part, to build it again at home. */
public final class LineScreen extends FitScreen {
    private static final int NATURAL_W = 427;
    private static final int NATURAL_H = 240;
    private static final int MAX_W = 580;
    private static final int MAX_H = 330;
    private static final int GAP = 6;
    private static final int HEAD = 27;
    private static final int FOOT = 25;
    private static final int LINE = 10;
    private static final int MOST_LINES = 2;
    private static final float BADGE = 12;
    private static final float YAW = 24;
    private static final float PITCH = 20;
    private static final float DEGREES = 0.35F;
    private static final float ZOOM_STEP = 1.12F;
    private static final int RULER = 0xFFFFD9A0;

    /** A numbered part of the line, in the order to build it; its texts are {@code gui.arffornia.guide.line.<id>}. */
    private record Mark(String id, BlockPos pos) {
    }

    private static final List<Mark> MARKS = List.of(new Mark("assembler", FirstLine.ASSEMBLER_CONTROLLER), new Mark("firebox", FirstLine.FIREBOX), new Mark("hopper", FirstLine.HOPPER),
            new Mark("smelter", FirstLine.SMELTER_CONTROLLER), new Mark("tar_out", FirstLine.TAR_OUT), new Mark("tar_in", FirstLine.TAR_IN));

    @Nullable
    private final Screen parent;
    private final FirstLine line;
    private final PlanView view;
    private int layer;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    @Nullable
    private Mark lit;

    private LineScreen(FirstLine line, @Nullable Screen parent) {
        super(Component.translatable("gui.arffornia.guide.line"));
        this.line = line;
        this.parent = parent;
        view = new PlanView(line.plan(), YAW, PITCH);
    }

    public static void open(@Nullable Screen parent) {
        FirstLine.of(MultiblockDefinitions.client()).ifPresent(line -> Minecraft.getInstance().setScreen(new LineScreen(line, parent)));
    }

    /** Whether {@code controller} belongs to a machine of the line. */
    static boolean uses(Block controller) {
        return FirstLine.of(MultiblockDefinitions.client()).filter(line -> line.plan().definition().trigger() == controller || line.assembler().trigger() == controller).isPresent();
    }

    private Block block(Mark mark) {
        return line.plan().blocks().stream().filter(placed -> placed.pos().equals(mark.pos())).findFirst().orElseThrow().state().getBlock();
    }

    @Override
    protected int naturalWidth() {
        return NATURAL_W;
    }

    @Override
    protected int naturalHeight() {
        return NATURAL_H;
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(panelX, panelY, panelW, panelH);
    }

    private int sideWidth() {
        return panelW * 9 / 20;
    }

    private int sideX() {
        return panelX + panelW - GAP - sideWidth();
    }

    @Override
    protected void init() {
        fitInit();
        panelW = Math.min(width - 12, MAX_W);
        panelH = Math.min(height - 10, MAX_H);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int bodyH = panelH - HEAD - GAP;
        ViewArea area = new ViewArea(panelX + GAP, panelY + HEAD, sideX() - 2 * GAP - panelX, bodyH);
        addRenderableOnly(area);
        addRenderableWidget(new LayerSlider(area.getX() + area.getWidth() - 4 - LayerSlider.WIDTH, area.getY() + 5, line.plan().height(), layer, this::showLayer));
        addWidget(area);
        int row = (bodyH - FOOT) / MARKS.size();
        for (int i = 0; i < MARKS.size(); i++) {
            Mark mark = MARKS.get(i);
            int number = i + 1;
            Block block = block(mark);
            addRenderableWidget(new SheetButton(sideX(), panelY + HEAD + i * row, sideWidth(), row - 1, name(mark, block), (g, button, isLit) -> row(g, button, mark, block, number, isLit),
                    () -> toggleLayer(mark.pos().getY() + 1)));
        }
        Component back = Component.translatable("gui.arffornia.guide.back");
        addRenderableWidget(new SheetButton(sideX(), panelY + panelH - GAP - FOOT + 1, sideWidth(), FOOT - 1, back,
                (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(), back, false, isLit), this::onClose));
    }

    private void toggleLayer(int asked) {
        showLayer(asked == layer ? 0 : asked);
        rebuildWidgets();
    }

    private void showLayer(int layer) {
        this.layer = layer;
        view.showLayers(layer == 0 ? line.plan().height() : layer);
    }

    private Component name(Mark mark, Block block) {
        return block == line.plan().definition().trigger() ? line.plan().definition().master().getName()
                : block == line.assembler().trigger() ? line.assembler().master().getName() : PartNames.of(block);
    }

    private void row(GuiGraphics g, SheetButton button, Mark mark, Block block, int number, boolean isLit) {
        int x = button.getX(), y = button.getY(), height = button.getHeight();
        if (isLit) {
            lit = mark;
        }
        g.fill(x, y, x + button.getWidth(), y + height, isLit ? MachineSheetScreen.ROW_LIT : MachineSheetScreen.ROW_FILL);
        badge(g, number, x + 4 + BADGE / 2, y + height / 2F, isLit);
        float icon = PlanIcons.itemSize(18, height);
        TutorialPaint.item(g, new ItemStack(block), x + 7 + BADGE + icon / 2, y + height / 2F, icon);
        float left = x + 11 + BADGE + icon;
        List<FormattedText> lines = ArfKit.wrap(Component.translatable("gui.arffornia.guide.line." + mark.id()), ArfKit.Font.TEXT, ArfKit.CAPTION, x + button.getWidth() - 3 - left, MOST_LINES);
        float top = y + (height - LINE * (1 + lines.size())) / 2F;
        ArfKit.text(g, button.getMessage(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, left, top, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, lines, ArfKit.CAPTION, LINE, left, top + LINE, ArfPlate.SOFT, TutorialPaint.Align.LEFT);
    }

    private static void badge(GuiGraphics g, int number, float cx, float cy, boolean isLit) {
        float x = ArfKit.pixel(cx - BADGE / 2), y = ArfKit.pixel(cy - BADGE / 2);
        ArfPlate.box(g, x, y, BADGE, BADGE, isLit ? 0xFFFFFFFF : RULER, isLit ? 0xFF8A4A1C : 0xFF17101A);
        ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.step_number", number), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + BADGE / 2, y, BADGE, ArfPlate.TITLE, TutorialPaint.Align.CENTER);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ArfPlate.plate(g, panelX, panelY, panelW, panelH, 6, ArfPlate.EDGE);
        float x = panelX + GAP + ArfKit.text(g, title, ArfKit.Font.DISPLAY, ArfKit.DISPLAY, panelX + GAP, panelY + 7, ArfPlate.TITLE, TutorialPaint.Align.LEFT) + 7;
        ArfKit.centredText(g, ArfKit.fit(Component.translatable("gui.arffornia.guide.line.about"), ArfKit.Font.TEXT, ArfKit.CAPTION, panelX + panelW - GAP - x), ArfKit.Font.TEXT, ArfKit.CAPTION, x,
                panelY + 5, 18, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /** The line in 3D with a number on each part and its layers counted at its left: drag to turn, scroll to zoom. */
    private final class ViewArea extends AbstractWidget implements GuiLint.Surface {
        private ViewArea(int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("gui.arffornia.guide.turn"));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            ArfPlate.box(g, getX(), getY(), width, height, 0xFF57465C, 0xFF17101A);
            view.margins(16, 21);
            g.pose().pushPose();
            g.pose().translate(getX(), getY(), 0);
            view.draw(g, width, height, partialTick);
            ruler(g);
            for (int i = 0; i < MARKS.size(); i++) {
                Mark mark = MARKS.get(i);
                if (layer == 0 || mark.pos().getY() < layer) {
                    Vec2 at = view.project(mark.pos(), Vec3.atCenterOf(mark.pos()));
                    badge(g, i + 1, at.x, at.y, mark == lit);
                }
            }
            g.pose().popPose();
            lit = null;
            ArfKit.text(g, getMessage(), ArfKit.Font.TEXT, ArfKit.CAPTION, getX() + 9, getY() + 6, MachineSheetScreen.QUIET, TutorialPaint.Align.LEFT);
        }

        /** The layers, counted from the ground beside the Smelter. */
        private void ruler(GuiGraphics g) {
            float beside = line.plan().span(Direction.Axis.X) + 0.5F;
            int layers = line.plan().height();
            Vec2 low = at(beside, 0), high = at(beside, layers);
            ArfKit.stroke(g, RULER, low.x, low.y, high.x, high.y, 1);
            for (int y = 0; y <= layers; y++) {
                Vec2 tick = at(beside, y);
                ArfKit.stroke(g, RULER, tick.x - 3, tick.y, tick.x + 3, tick.y, 1);
                if (y < layers) {
                    Vec2 middle = at(beside, y + 0.5F);
                    ArfKit.centredText(g, Component.translatable("gui.arffornia.tutorial.step_number", y + 1), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, middle.x - 5, middle.y - 6, 12, RULER, TutorialPaint.Align.RIGHT);
                }
            }
        }

        private Vec2 at(float x, float y) {
            return view.project(BlockPos.ZERO, new Vec3(x, y, 0));
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            view.turn((float) dragX * DEGREES, (float) dragY * DEGREES);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            view.zoom(scrollY > 0 ? ZOOM_STEP : 1 / ZOOM_STEP);
            return true;
        }

        @Override
        public void playDownSound(SoundManager sounds) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
