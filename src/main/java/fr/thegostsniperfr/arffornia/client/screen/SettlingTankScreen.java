package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.MachineFamily;
import fr.thegostsniperfr.arffornia.client.gui.MachineKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/**
 * The Settling Tank in the machine screens' look (owner pick 2026-12-16): the name on the heat family's plaque, the
 * tank as a glass gauge with its fluid, slag settling to the bottom while lava rests in it, the slag led out to its slot
 * along the filling arrow; what it holds and its size beside the tank.
 */
public class SettlingTankScreen extends AbstractContainerScreen<SettlingTankMenu> {
    private static final int TANK_X = 9;
    private static final int TANK_Y = 20;
    private static final int TANK_W = 36;
    private static final int TANK_H = 49;
    private static final int ARROW_X = SettlingTankMenu.SLAG_X - VanillaGui.ARROW_W - 4;
    private static final int TEXT_X = 50;
    private float ticks;

    public SettlingTankScreen(SettlingTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.titleLabelY = 6;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
    }

    @Override
    public void containerTick() {
        super.containerTick();
        ticks++;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(TANK_X, TANK_Y, TANK_W, TANK_H, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.arffornia.settling_tank.amount_exact", menu.amount(), menu.capacity()),
                    Component.translatable("gui.arffornia.settling_tank.size", menu.width(), menu.height(), menu.depth())), mouseX, mouseY);
        } else if (isHovering(ARROW_X, SettlingTankMenu.SLAG_Y, VanillaGui.ARROW_W, 16, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.settling_tank.slag_hint"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        VanillaGui.panel(graphics, x, y, imageWidth, imageHeight);
        menu.slots.forEach(slot -> VanillaGui.slot(graphics, x + slot.x, y + slot.y));
        MachineKit.glassGauge(graphics, MachineFamily.HEAT, x + TANK_X, y + TANK_Y, TANK_W, TANK_H, menu.fluid(), menu.amount(), menu.capacity());
        float progress = menu.progress() / (float) MachineData.PROGRESS_SCALE;
        boolean settling = menu.status() == MachineStatus.RUNNING;
        int floor = y + TANK_Y + TANK_H - 4;
        int layer = Math.round(progress * 5);
        if (layer > 0) {
            VanillaGui.tile(graphics, VanillaGui.block("gravel"), x + TANK_X + 3, floor - layer, TANK_W - 4, layer);
        }
        if (settling) {
            float t = ticks + partialTick;
            int fluidTop = floor - Math.round((TANK_H - 8) * Math.min(1F, menu.amount() / (float) Math.max(1, menu.capacity())));
            for (int k = 0; k < 4; k++) {
                float phase = (t / 60F + k / 4F) % 1F;
                int py = fluidTop + Math.round(phase * (floor - layer - fluidTop - 2));
                int px = x + TANK_X + 5 + k * 8;
                graphics.fill(px, py, px + 2, py + 2, 0xFF3C3A38);
            }
        }
        int pipeY = y + SettlingTankMenu.SLAG_Y + 8;
        int pipeFrom = x + TANK_X + TANK_W + 2;
        int pipeTo = x + ARROW_X - 3;
        VanillaGui.pipe(graphics, 3, pipeFrom, pipeY, pipeTo, pipeY);
        // flanges, so the long run reads as a pipe and not as an empty progress bar
        for (int fx = pipeFrom + 12; fx < pipeTo - 4; fx += 18) {
            graphics.fill(fx, pipeY - 3, fx + 2, pipeY + 4, VanillaGui.PIPE_EDGE);
        }
        if (settling) {
            // slag pellets riding the pipe toward the slot while the tank settles
            int run = pipeTo - pipeFrom - 2;
            int shift = Math.round((ticks + partialTick) / 2F) % 12;
            for (int px = shift; px < run; px += 12) {
                graphics.fill(pipeFrom + 1 + px, pipeY, pipeFrom + 3 + px, pipeY + 1, 0xFF3C3A38);
            }
        }
        VanillaGui.arrow(graphics, x + ARROW_X, y + SettlingTankMenu.SLAG_Y, settling ? progress : 0F);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Component fluid = menu.amount() > 0 && menu.fluid() != Fluids.EMPTY
                ? new FluidStack(menu.fluid(), 1).getHoverName()
                : Component.translatable("gui.arffornia.settling_tank.empty");
        MachineKit.plaque(graphics, font, MachineFamily.HEAT, 6, 3, title);
        graphics.drawString(font, fluid, TEXT_X, 20, VanillaGui.LABEL, false);
        graphics.drawString(font, Component.translatable("gui.arffornia.settling_tank.amount", menu.amount() / 1000, menu.capacity() / 1000),
                TEXT_X, 31, VanillaGui.STEP_IDLE, false);
        MachineStatus status = menu.status();
        Component text = status == MachineStatus.RUNNING
                ? Component.translatable("gui.arffornia.settling_tank.settling")
                : Component.translatable(status.translationKey());
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, VanillaGui.LABEL, false);
        graphics.drawString(font, text, TEXT_X, 42,
                status == MachineStatus.RUNNING ? VanillaGui.STEP_DONE : status == MachineStatus.OUTPUT_FULL ? VanillaGui.RED : VanillaGui.STEP_IDLE, false);
    }
}
