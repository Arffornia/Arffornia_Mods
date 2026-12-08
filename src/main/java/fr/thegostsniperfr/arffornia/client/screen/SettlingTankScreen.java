package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.settling.SettlingTankMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The Settling Tank screen, drawn by the component kit like {@link MachineScreen}: a tank gauge filled with the stored
 * fluid, what it holds out of its capacity, the tank's size, and the slag slot with the settling progress.
 */
public class SettlingTankScreen extends AbstractContainerScreen<SettlingTankMenu> {
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_X = SettlingTankMenu.SLAG_X - ARROW_WIDTH - 4;
    private static final int GAUGE_X = 9;
    private static final int GAUGE_Y = 18;
    private static final int GAUGE_WIDTH = 34;
    private static final int GAUGE_HEIGHT = 50;
    private static final int TEXT_X = 50;

    public SettlingTankScreen(SettlingTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.settling_tank.amount_exact", menu.amount(), menu.capacity()), mouseX, mouseY);
        } else if (isHovering(ARROW_X, SettlingTankMenu.SLAG_Y, ARROW_WIDTH, 16, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.settling_tank.slag_hint"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        ArfKit.panel(graphics, x, y, imageWidth, imageHeight);
        ArfKit.slots(graphics, x, y, menu.slots);
        renderGauge(graphics, x + GAUGE_X, y + GAUGE_Y);
        ArfKit.progress(graphics, x + ARROW_X, y + SettlingTankMenu.SLAG_Y + 4, ARROW_WIDTH, 8, menu.progress() / (float) MachineData.PROGRESS_SCALE);
    }

    private void renderGauge(GuiGraphics graphics, int x, int y) {
        ArfKit.well(graphics, x - 1, y - 1, GAUGE_WIDTH + 2, GAUGE_HEIGHT + 2);
        int capacity = menu.capacity();
        if (capacity > 0 && menu.amount() > 0 && menu.fluid() != Fluids.EMPTY) {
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
        }
        for (int mark = 1; mark < 4; mark++) {
            int markY = y + GAUGE_HEIGHT * mark / 4;
            graphics.fill(x, markY, x + 4, markY + 1, ArfTokens.PLUM_300);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Component fluid = menu.amount() > 0 && menu.fluid() != Fluids.EMPTY
                ? new FluidStack(menu.fluid(), 1).getHoverName()
                : Component.translatable("gui.arffornia.settling_tank.empty");
        int textW = imageWidth - TEXT_X - 8;
        ArfKit.containerTitle(graphics, title, titleLabelX, 5, imageWidth - 2 * titleLabelX);
        ArfKit.text(graphics, ArfKit.fit(fluid, ArfKit.Font.UI, ArfKit.BODY, textW), ArfKit.Font.UI, ArfKit.BODY, TEXT_X, 20, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.text(graphics, ArfKit.fit(Component.translatable("gui.arffornia.settling_tank.amount", menu.amount() / 1000, menu.capacity() / 1000),
                ArfKit.Font.BODY, ArfKit.CAPTION, textW), ArfKit.Font.BODY, ArfKit.CAPTION, TEXT_X, 32, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        ArfKit.text(graphics, ArfKit.fit(Component.translatable("gui.arffornia.settling_tank.size", menu.width(), menu.height(), menu.depth()),
                ArfKit.Font.BODY, ArfKit.CAPTION, textW), ArfKit.Font.BODY, ArfKit.CAPTION, TEXT_X, 44, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        MachineStatus status = menu.status();
        Component text = status == MachineStatus.RUNNING
                ? Component.translatable("gui.arffornia.settling_tank.settling")
                : Component.translatable(status.translationKey());
        float statusWidth = ArfKit.width(text, ArfKit.Font.LABEL, ArfKit.CAPTION);
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, (int) (imageWidth - 2 * inventoryLabelX - statusWidth - 8));
        ArfKit.text(graphics, text, ArfKit.Font.LABEL, ArfKit.CAPTION, imageWidth - 8, inventoryLabelY,
                status == MachineStatus.RUNNING ? ArfTokens.SECOND_TEXT : ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
    }
}
