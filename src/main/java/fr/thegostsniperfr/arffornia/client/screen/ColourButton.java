package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.PixelText;
import fr.thegostsniperfr.arffornia.client.rocket.RocketMiniature;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Over the small site: the team's pennant in its colour, with the word where there is room. A click shows the colours. */
class ColourButton extends ArfButton {
    static final int H = 15;
    private static final int FLAG_W = 15;
    private static final Component LABEL = Component.translatable("gui.arffornia.team_colour");
    private final SpaceElevatorBlockEntity site;
    private final boolean isNamed;

    ColourButton(int right, int y, boolean isNamed, SpaceElevatorBlockEntity site, Consumer<ArfButton> action) {
        super(right - width(isNamed), y, width(isNamed), H, LABEL, ArfKit.Variant.SECONDARY, action);
        this.site = site;
        this.isNamed = isNamed;
        setTooltip(Tooltip.create(Component.translatable("gui.arffornia.team_colour.tooltip")));
    }

    private static int width(boolean isNamed) {
        return isNamed ? FLAG_W + PixelText.width(LABEL) + 5 : FLAG_W;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().translate(0, 0, RocketMiniature.IN_FRONT);
        int text = ArfKit.buttonPlate(g, getX(), getY(), width, height, getMessage(), ArfKit.Variant.SECONDARY, isHoveredOrFocused(), active);
        TeamColour colour = site.colour();
        int x = getX() + 4, y = getY() + 2;
        g.fill(x - 1, y, x + 8, y + 1, ArfTokens.TEXT);
        g.fill(x, y + 1, x + 7, y + 11, 0xFF000000 | colour.ink);
        g.fill(x + 1, y + 1, x + 6, y + 10, 0xFF000000 | colour.rgb);
        g.fill(x + 2, y + 3, x + 5, y + 6, 0xFF000000 | colour.ink);
        // The swallow tail.
        g.fill(x + 3, y + 8, x + 4, y + 11, ArfTokens.SURFACE);
        if (isNamed) {
            PixelText.centred(g, LABEL, getX() + FLAG_W - 1, getY(), width - FLAG_W - 1, height, text);
        }
        g.pose().popPose();
    }
}
