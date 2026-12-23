package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.screen.ElevatorGoal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Consumer;

/** One milestone the team can target next: its icon and its name. A click shows what it unlocks and asks for. */
class NextGoalButton extends AbstractButton {
    static final int H = 18;
    private static final int NAME_X = 21;
    private final ElevatorGoal.Next next;
    private final ItemStack icon;
    private final Consumer<ElevatorGoal.Next> onPick;
    boolean isPicked;

    NextGoalButton(int x, int y, int width, ElevatorGoal.Next next, Consumer<ElevatorGoal.Next> onPick) {
        super(x, y, width, H, WebsiteText.of(next.name()));
        this.next = next;
        this.onPick = onPick;
        Item item = SpaceElevatorBlockEntity.requiredItem(next.icon());
        this.icon = new ItemStack(item == null || item == Items.AIR ? Items.BOOK : item);
    }

    private Component name() {
        return WebsiteText.of(next.name());
    }

    private float nameWidth() {
        return width - NAME_X - ArfTokens.SPACE_2;
    }

    @Override
    public void onPress() {
        onPick.accept(next);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ArfKit.framed(g, getX(), getY(), width, height, ArfKit.CUT, 0, ArfKit.CUT, 0, isPicked ? ArfTokens.ACCENT : ArfKit.CONTROL_BORDER,
                isPicked || isHoveredOrFocused() ? ArfTokens.SURFACE_RAISED : ArfTokens.SURFACE);
        g.renderItem(icon, getX() + 2, getY() + 1);
        ArfKit.centredText(g, ArfKit.fit(name(), ArfKit.Font.LABEL, ArfKit.BODY, nameWidth()), ArfKit.Font.LABEL, ArfKit.BODY, getX() + NAME_X, getY(),
                height, active ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
