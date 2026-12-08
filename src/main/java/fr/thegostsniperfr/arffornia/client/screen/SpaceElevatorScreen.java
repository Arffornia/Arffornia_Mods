package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Space Elevator: its storage on the left, and on the right the targeted milestone (stage, name, what to deliver
 * with how much is inside, what it unlocks), the Launch button and the player's inventory. Two kit panels sized to
 * the 320x240 GUI canvas; the slots are where {@link SpaceElevatorMenu} puts them.
 */
public class SpaceElevatorScreen extends AbstractContainerScreen<SpaceElevatorMenu> implements TutorialWidgetHost {
    private static final int STORAGE_W = 140;
    private static final int SIDE_W = 176;
    private static final int LABEL_Y = 34;
    private ArfButton launchButton;
    private boolean launchPacketSent = false;

    public SpaceElevatorScreen(SpaceElevatorMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.imageWidth = SpaceElevatorMenu.SIDE_X + SIDE_W;
        this.imageHeight = 208;
        this.inventoryLabelX = SpaceElevatorMenu.SIDE_X + 8;
        this.inventoryLabelY = SpaceElevatorMenu.PLAYER_INVENTORY_Y - 12;
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        Component buttonText = this.menu.isMilestoneCompleted
                ? Component.translatable("gui.arffornia.space_elevator.completed")
                : Component.translatable("gui.arffornia.space_elevator.launch");
        this.launchButton = this.addRenderableWidget(new ArfButton(this.leftPos + SpaceElevatorMenu.UNLOCKS_X - 1, this.topPos + 84, 72, ArfKit.BUTTON_H,
                buttonText, ArfKit.Variant.PRIMARY, button -> {
                    PacketDistributor.sendToServer(new ServerboundLaunchElevatorPacket(this.menu.blockEntity.getBlockPos()));
                    this.launchPacketSent = true;
                }));
    }

    @Override
    public int[] tutorialWidget(String id) {
        return "launch".equals(id) && launchButton != null
                ? new int[] {launchButton.getX(), launchButton.getY(), launchButton.getWidth(), launchButton.getHeight()} : null;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(g, leftPos, topPos, STORAGE_W, imageHeight);
        ArfKit.panel(g, leftPos + SpaceElevatorMenu.SIDE_X, topPos, SIDE_W, imageHeight);
        ArfKit.slots(g, leftPos, topPos, menu.slots);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.launchButton.active = !this.launchPacketSent && !this.menu.isMilestoneCompleted
                && this.menu.blockEntity.areRequirementsMet(this.menu.initialDetails);
        super.render(g, mouseX, mouseY, partialTick);
        this.renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        ArfKit.containerTitle(g, Component.translatable("gui.arffornia.space_elevator.inventory"), 8, 5, STORAGE_W - 16);
        ArfKit.label(g, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, SIDE_W - 16);

        int x = SpaceElevatorMenu.SIDE_X + 8;
        ArfforniaApiDtos.MilestoneDetails details = this.menu.initialDetails;
        if (details == null) {
            ArfKit.containerTitle(g, this.title, x, 5, SIDE_W - 16);
            return;
        }
        Component stage = Component.translatable("gui.arffornia.space_elevator.stage",
                details.stageNumber() != null
                        ? Component.translatable("gui.arffornia.space_elevator.stage_number", details.stageNumber())
                        : Component.translatable("gui.arffornia.space_elevator.stage_unknown"));
        ArfKit.label(g, stage, x, 5, SIDE_W - 16);
        Component name = ArfKit.fit(Component.translatable("gui.arffornia.space_elevator.milestone", details.name()), ArfKit.Font.DISPLAY,
                ArfKit.TITLE, SIDE_W - 16);
        ArfKit.text(g, name, ArfKit.Font.DISPLAY, ArfKit.TITLE, x, 17, ArfTokens.ACCENT_TEXT, TutorialPaint.Align.LEFT);

        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.requirements"), x, LABEL_Y, SpaceElevatorMenu.UNLOCKS_X - x - 8);
        ArfKit.label(g, Component.translatable("gui.arffornia.space_elevator.unlocks"), SpaceElevatorMenu.UNLOCKS_X - 1, LABEL_Y, 72);
        for (int i = 0; i < Math.min(details.requirements().size(), 3); i++) {
            renderRequirementProgress(g, details.requirements().get(i), x, SpaceElevatorMenu.DETAILS_Y + i * 18);
        }
    }

    private void renderRequirementProgress(GuiGraphics g, ArfforniaApiDtos.MilestoneRequirement req, int x, int y) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(req.itemId()));
        int countInInventory = this.menu.blockEntity.countItems(item);
        boolean done = countInInventory >= req.amount();
        Component progressText = Component.translatable("gui.arffornia.progress_count", countInInventory, req.amount());
        int textX = x + 20;
        int barW = SpaceElevatorMenu.UNLOCKS_X - 8 - textX;
        ArfKit.text(g, ArfKit.fit(progressText, ArfKit.Font.LABEL, ArfKit.CAPTION, barW), ArfKit.Font.LABEL, ArfKit.CAPTION, textX, y - 1,
                done ? ArfTokens.SECOND_TEXT : ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.progress(g, textX, y + 10, barW, 6, req.amount() > 0 ? countInInventory / (float) req.amount() : 1);
    }
}
