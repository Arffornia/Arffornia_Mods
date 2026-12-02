package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The Settling Tank screen, drawn without a texture like {@link MachineScreen}: a tank gauge filled with the stored
 * fluid, what it holds out of its capacity, the tank's size, and the slag slot with the settling progress.
 */
public class SettlingTankScreen extends AbstractContainerScreen<SettlingTankMenu> {
    private static final ResourceLocation ARROW_SPRITE = ResourceLocation.withDefaultNamespace("container/furnace/burn_progress");
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_HEIGHT = 16;
    private static final int ARROW_X = SettlingTankMenu.SLAG_X - ARROW_WIDTH - 4;
    private static final int GAUGE_X = 9;
    private static final int GAUGE_Y = 18;
    private static final int GAUGE_WIDTH = 34;
    private static final int GAUGE_HEIGHT = 50;
    private static final int TEXT_X = 50;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int DARK = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int TEXT = 0xFF404040;

    public SettlingTankScreen(SettlingTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.settling_tank.amount_exact", menu.amount(), menu.capacity()), mouseX, mouseY);
        } else if (isHovering(ARROW_X, SettlingTankMenu.SLAG_Y, ARROW_WIDTH, ARROW_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.settling_tank.slag_hint"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        bevel(graphics, x, y, imageWidth, imageHeight, LIGHT, DARK);
        for (Slot slot : menu.slots) {
            bevel(graphics, x + slot.x - 1, y + slot.y - 1, 18, 18, DARK, LIGHT);
            graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, SLOT);
        }
        renderGauge(graphics, x + GAUGE_X, y + GAUGE_Y);
        renderArrow(graphics, x + ARROW_X, y + SettlingTankMenu.SLAG_Y);
    }

    private void renderGauge(GuiGraphics graphics, int x, int y) {
        bevel(graphics, x - 1, y - 1, GAUGE_WIDTH + 2, GAUGE_HEIGHT + 2, DARK, LIGHT);
        graphics.fill(x, y, x + GAUGE_WIDTH, y + GAUGE_HEIGHT, SLOT);
        int capacity = menu.capacity();
        if (capacity <= 0 || menu.amount() <= 0 || menu.fluid() == Fluids.EMPTY) {
            return;
        }
        int filled = Math.max(1, (int) ((long) GAUGE_HEIGHT * Math.min(menu.amount(), capacity) / capacity));
        FluidStack stack = new FluidStack(menu.fluid(), 1);
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(menu.fluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(stack));
        int tint = extensions.getTintColor(stack);
        float red = (tint >> 16 & 0xFF) / 255.0F;
        float green = (tint >> 8 & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        int top = y + GAUGE_HEIGHT - filled;
        graphics.enableScissor(x, top, x + GAUGE_WIDTH, y + GAUGE_HEIGHT);
        for (int tileY = y + GAUGE_HEIGHT - 16; tileY > top - 16; tileY -= 16) {
            for (int tileX = x; tileX < x + GAUGE_WIDTH; tileX += 16) {
                graphics.blit(tileX, tileY, 0, 16, 16, sprite, red, green, blue, 1.0F);
            }
        }
        graphics.disableScissor();
        for (int mark = 1; mark < 4; mark++) {
            int markY = y + GAUGE_HEIGHT * mark / 4;
            graphics.fill(x, markY, x + 5, markY + 1, DARK);
        }
    }

    private void renderArrow(GuiGraphics graphics, int x, int y) {
        int progress = menu.progress();
        graphics.fill(x, y + 6, x + ARROW_WIDTH - 6, y + 10, SLOT);
        if (progress > 0) {
            int width = Math.min(ARROW_WIDTH, (int) Math.ceil(ARROW_WIDTH * (double) progress / MachineData.PROGRESS_SCALE));
            graphics.blitSprite(ARROW_SPRITE, ARROW_WIDTH, ARROW_HEIGHT, 0, 0, x, y, width, ARROW_HEIGHT);
        }
    }

    private static void bevel(GuiGraphics graphics, int x, int y, int width, int height, int topLeft, int bottomRight) {
        graphics.fill(x, y, x + width, y + 1, topLeft);
        graphics.fill(x, y, x + 1, y + height, topLeft);
        graphics.fill(x, y + height - 1, x + width, y + height, bottomRight);
        graphics.fill(x + width - 1, y, x + width, y + height, bottomRight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        Component fluid = menu.amount() > 0 && menu.fluid() != Fluids.EMPTY
                ? new FluidStack(menu.fluid(), 1).getHoverName()
                : Component.translatable("gui.arffornia.settling_tank.empty");
        graphics.drawString(font, fluid, TEXT_X, 20, TEXT, false);
        graphics.drawString(font, Component.translatable("gui.arffornia.settling_tank.amount", menu.amount() / 1000, menu.capacity() / 1000),
                TEXT_X, 31, TEXT, false);
        graphics.drawString(font, Component.translatable("gui.arffornia.settling_tank.size", menu.width(), menu.height(), menu.depth()),
                TEXT_X, 42, TEXT, false);
        MachineStatus status = menu.status();
        Component text = status == MachineStatus.RUNNING
                ? Component.translatable("gui.arffornia.settling_tank.settling")
                : Component.translatable(status.translationKey());
        graphics.drawString(font, text, imageWidth - 8 - font.width(text), inventoryLabelY, TEXT, false);
    }
}
