package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.rocket.RocketMiniature;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;

import java.util.function.Consumer;

/** One of the colours a team can wear; the one it wears has a check. */
class ColourSwatch extends AbstractButton {
    static final int SIZE = 13;
    private final TeamColour colour;
    private final Consumer<TeamColour> onPick;
    boolean isWorn;

    ColourSwatch(int x, int y, TeamColour colour, Consumer<TeamColour> onPick) {
        super(x, y, SIZE, SIZE, colour.label());
        this.colour = colour;
        this.onPick = onPick;
        setTooltip(Tooltip.create(colour.label()));
    }

    @Override
    public void onPress() {
        onPick.accept(colour);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().translate(0, 0, RocketMiniature.IN_FRONT);
        g.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, isWorn || isHoveredOrFocused() ? ArfTokens.TEXT : ArfKit.CONTROL_BORDER);
        g.fill(getX() + 1, getY() + 1, getX() + SIZE - 1, getY() + SIZE - 1, 0xFF000000 | colour.rgb);
        if (isWorn) {
            ArfKit.check(g, getX() + SIZE / 2F, getY() + SIZE / 2F, 7, 0xFF000000 | colour.ink);
        }
        g.pose().popPose();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
