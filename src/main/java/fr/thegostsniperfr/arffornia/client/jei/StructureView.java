package fr.thegostsniperfr.arffornia.client.jei;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPlan;
import guideme.color.LightDarkMode;
import guideme.document.LytPoint;
import guideme.document.LytRect;
import guideme.document.LytSize;
import guideme.scene.CameraSettings;
import guideme.scene.GuidebookLevelRenderer;
import guideme.scene.GuidebookScene;
import guideme.scene.PerspectivePreset;
import guideme.scene.level.GuidebookLevel;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;

/** The structure in 3D, drawn by GuideME's scene renderer: drag to turn, scroll for the layers. Loaded only with GuideME. */
final class StructureView implements IRecipeWidget, IJeiGuiEventListener {
    private static final int BACKGROUND = 0xFF2B2B2B;
    private static final float PIXELS_PER_BLOCK_AT_ZOOM_1 = 10;
    private static final float DEGREES_PER_PIXEL = 1.5F;
    private static final float MAX_PITCH = 89;

    private final MultiblockPlan plan;
    private final StructureCategory.Layers layers;
    private final ScreenRectangle area;
    private final CameraSettings camera = new CameraSettings();
    private GuidebookScene scene;
    private int built;

    StructureView(MultiblockPlan plan, StructureCategory.Layers layers, ScreenRectangle area) {
        this.plan = plan;
        this.layers = layers;
        this.area = area;
        float x = plan.span(Direction.Axis.X);
        float y = plan.height();
        float z = plan.span(Direction.Axis.Z);
        camera.setViewportSize(new LytSize(area.width(), area.height()));
        camera.setPerspectivePreset(PerspectivePreset.ISOMETRIC_NORTH_EAST);
        camera.setRotationCenter(new Vector3f(x / 2, y / 2, z / 2));
        camera.setZoom(Math.min(area.width(), area.height()) / (PIXELS_PER_BLOCK_AT_ZOOM_1 * (float) Math.sqrt(x * x + y * y + z * z)));
        rebuild();
        scene.centerScene();
    }

    private void rebuild() {
        GuidebookLevel level = new GuidebookLevel();
        for (BlockPlacement block : plan.blocks()) {
            if (block.pos().getY() < layers.shown) {
                level.setBlockAndUpdate(block.pos(), block.state());
            }
        }
        scene = new GuidebookScene(level, camera);
        built = layers.shown;
    }

    @Override
    public ScreenPosition getPosition() {
        return area.position();
    }

    @Override
    public ScreenRectangle getArea() {
        return area;
    }

    private LytRect bounds() {
        return new LytRect(0, 0, area.width(), area.height());
    }

    @Override
    public void drawWidget(GuiGraphics graphics, double mouseX, double mouseY) {
        if (built != layers.shown) {
            rebuild();
        }
        graphics.fill(0, 0, area.width(), area.height(), BACKGROUND);
        graphics.flush();
        Window window = Minecraft.getInstance().getWindow();
        double scale = window.getGuiScale();
        LytRect onScreen = bounds().transform(graphics.pose().last().pose());
        ArfKit.scissor(graphics, 0, 0, area.width(), area.height());
        RenderSystem.viewport((int) (onScreen.x() * scale), (int) (window.getHeight() - onScreen.bottom() * scale),
                (int) (onScreen.width() * scale), (int) (onScreen.height() * scale));
        GuidebookLevelRenderer.getInstance().render(scene.getLevel(), camera, List.of(), LightDarkMode.LIGHT_MODE);
        RenderSystem.viewport(0, 0, window.getWidth(), window.getHeight());
        graphics.disableScissor();
    }

    private Optional<BlockPlacement> blockAt(double mouseX, double mouseY) {
        if (mouseX < 0 || mouseY < 0 || mouseX >= area.width() || mouseY >= area.height()) {
            return Optional.empty();
        }
        BlockHitResult hit = scene.pickBlock(new LytPoint((float) mouseX, (float) mouseY), bounds());
        if (hit.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }
        BlockPos pos = hit.getBlockPos();
        return plan.blocks().stream().filter(block -> block.pos().equals(pos)).findFirst();
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        blockAt(mouseX, mouseY).ifPresent(block -> {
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
        camera.setRotationY(camera.getRotationY() + (float) dragX * DEGREES_PER_PIXEL);
        camera.setRotationX(Math.clamp(camera.getRotationX() + (float) dragY * DEGREES_PER_PIXEL, -MAX_PITCH, MAX_PITCH));
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        layers.show(layers.shown + (int) Math.signum(scrollY));
        return true;
    }
}
