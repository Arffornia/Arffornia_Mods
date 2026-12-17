package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** A tank drawn in a well: the fluid's still texture up to its level, and quarter marks. */
public final class FluidGauge {
    private FluidGauge() {
    }

    public static void render(GuiGraphics graphics, int x, int y, int width, int height, Fluid fluid, int amount, int capacity) {
        ArfKit.well(graphics, x - 1, y - 1, width + 2, height + 2);
        if (capacity > 0 && amount > 0 && fluid != Fluids.EMPTY) {
            int filled = Math.max(1, (int) ((long) height * Math.min(amount, capacity) / capacity));
            FluidStack stack = new FluidStack(fluid, 1);
            IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(stack));
            int tint = extensions.getTintColor(stack);
            float red = (tint >> 16 & 0xFF) / 255.0F;
            float green = (tint >> 8 & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;
            int top = y + height - filled;
            graphics.enableScissor(x, top, x + width, y + height);
            for (int tileY = y + height - 16; tileY > top - 16; tileY -= 16) {
                for (int tileX = x; tileX < x + width; tileX += 16) {
                    graphics.blit(tileX, tileY, 0, 16, 16, sprite, red, green, blue, 1.0F);
                }
            }
            graphics.disableScissor();
            // Dark fluids such as tar vanish against the well: outline the column and mark its surface.
            graphics.fill(x, top, x + 1, y + height, ArfTokens.PLUM_500);
            graphics.fill(x + width - 1, top, x + width, y + height, ArfTokens.PLUM_500);
            graphics.fill(x, top, x + width, top + 1, ArfTokens.PLUM_200);
        }
        for (int mark = 1; mark < 4; mark++) {
            int markY = y + height * mark / 4;
            graphics.fill(x, markY, x + 4, markY + 1, ArfTokens.PLUM_300);
        }
    }
}
