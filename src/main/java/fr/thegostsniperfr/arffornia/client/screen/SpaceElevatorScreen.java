package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.VanillaGui;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.screen.diagram.DiagramParts;
import fr.thegostsniperfr.arffornia.client.screen.diagram.StepState;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.network.ServerboundBuildElevatorPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundLaunchElevatorPacket;
import fr.thegostsniperfr.arffornia.screen.SpaceElevatorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The Space Elevator in the vanilla look (decision 2026-12-16): its storage on the left; on the right the goal tab
 * (the targeted milestone, what to deliver with how much is inside, what it unlocks, Launch) or the build tab (the
 * tower drawn phase by phase, the next phase's materials, Build), then the player's inventory. The two tabs stand on
 * the side panel's top edge like vanilla's. The build tab opens first while milestone deliveries are still closed.
 */
public class SpaceElevatorScreen extends AbstractContainerScreen<SpaceElevatorMenu> implements TutorialWidgetHost {
    private static final int TOP = SpaceElevatorMenu.TOP;
    private static final int STORAGE_W = 140;
    private static final int SIDE_X = SpaceElevatorMenu.SIDE_X;
    private static final int SIDE_W = 176;
    private static final int PANEL_H = 208;
    private static final int TAB_H = 28;
    private static final int BUTTON_Y = TOP + 88;
    private static final int TOWER_X = SIDE_X + 7;
    private static final int TOWER_Y = TOP + 6;
    private static final int TOWER_W = 50;
    private static final int TOWER_H = 78;
    private static final int COST_X = SIDE_X + 62;
    private static final int COST_Y = TOP + 19;
    private static final int COST_H = 17;
    private static final int RIGHT = SIDE_X + SIDE_W - 8;
    private static final ResourceLocation TAB = ResourceLocation.withDefaultNamespace("advancements/tab_above_middle");
    private static final ResourceLocation TAB_SELECTED = ResourceLocation.withDefaultNamespace("advancements/tab_above_middle_selected");
    private Button launchButton;
    private Button buildButton;
    private boolean launchPacketSent = false;
    private boolean buildTab;
    private String launchTip = "";
    private int tooltipPhase = -1;
    private int goalTabX;
    private int goalTabW;
    private int buildTabX;
    private int buildTabW;
    private float ticks;

    public SpaceElevatorScreen(SpaceElevatorMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.imageWidth = SIDE_X + SIDE_W;
        this.imageHeight = TOP + PANEL_H;
        this.inventoryLabelX = SIDE_X + 8;
        this.inventoryLabelY = SpaceElevatorMenu.PLAYER_INVENTORY_Y - 11;
        this.buildTab = !pMenu.blockEntity.deliveriesOpen();
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        Component buttonText = this.menu.isMilestoneCompleted
                ? Component.translatable("gui.arffornia.space_elevator.completed")
                : Component.translatable("gui.arffornia.space_elevator.launch");
        this.launchButton = this.addRenderableWidget(Button.builder(buttonText, button -> {
            PacketDistributor.sendToServer(new ServerboundLaunchElevatorPacket(this.menu.blockEntity.getBlockPos()));
            this.launchPacketSent = true;
        }).bounds(this.leftPos + SpaceElevatorMenu.UNLOCKS_X - 1, this.topPos + BUTTON_Y, 72, 20).build());
        this.buildButton = this.addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.space_elevator.build"),
                button -> PacketDistributor.sendToServer(new ServerboundBuildElevatorPacket(this.menu.blockEntity.getBlockPos())))
                .bounds(this.leftPos + TOWER_X, this.topPos + BUTTON_Y, TOWER_W, 20).build());
        this.buildTabX = SIDE_X + 4;
        this.buildTabW = tabWidth(buildTabLabel());
        this.goalTabX = this.buildTabX + this.buildTabW + 2;
        this.goalTabW = tabWidth(goalTabLabel());
        syncTab();
    }

    private int tabWidth(Component label) {
        return 6 + 16 + 3 + font.width(label) + 6;
    }

    private Component goalTabLabel() {
        return Component.translatable("gui.arffornia.space_elevator.tab.goal");
    }

    private Component buildTabLabel() {
        int phase = this.menu.blockEntity.phase();
        return phase >= ElevatorPhases.LAST
                ? Component.translatable("gui.arffornia.space_elevator.tab.built")
                : Component.translatable("gui.arffornia.space_elevator.tab.build", phase, ElevatorPhases.LAST);
    }

    private void syncTab() {
        this.menu.showingGoal = !buildTab;
        this.launchButton.visible = !buildTab;
        this.buildButton.visible = buildTab && this.menu.blockEntity.phase() < ElevatorPhases.LAST;
    }

    private Component opensLine(int phase) {
        return Component.translatable("gui.arffornia.space_elevator.opens_line", Component.translatable("gui.arffornia.space_elevator.opens." + phase));
    }

    /** Opens the build tab ({@code true}) or the goal tab; for tutorials and screenshots. */
    public void showBuildTab(boolean build) {
        this.buildTab = build;
        syncTab();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        ticks++;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - leftPos;
        double y = mouseY - topPos;
        if (button == 0 && y >= TOP - TAB_H + 4 && y < TOP) {
            if (x >= goalTabX && x < goalTabX + goalTabW) {
                showBuildTab(false);
                return true;
            }
            if (x >= buildTabX && x < buildTabX + buildTabW) {
                showBuildTab(true);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        double x = mouseX - guiLeft;
        double y = mouseY - guiTop;
        boolean onTabs = y >= TOP - TAB_H && y < TOP && x >= buildTabX && x < goalTabX + goalTabW;
        boolean inGap = y < TOP || x >= STORAGE_W && x < SIDE_X;
        return !onTabs && (inGap || super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button));
    }

    @Override
    public int[] tutorialWidget(String id) {
        return switch (id) {
            case "launch" -> launchButton != null && launchButton.visible ? bounds(launchButton) : null;
            case "build" -> buildButton != null && buildButton.visible ? bounds(buildButton) : null;
            case "build_tab" -> new int[] {leftPos + buildTabX, topPos + TOP - TAB_H + 4, buildTabW, TAB_H - 4};
            default -> null;
        };
    }

    private static int[] bounds(Button button) {
        return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        drawTab(g, buildTabX, buildTabLabel(), new ItemStack(Items.SCAFFOLDING), buildTab, false);
        drawTab(g, goalTabX, goalTabLabel(), new ItemStack(Items.FILLED_MAP), !buildTab, false);
        VanillaGui.panel(g, x, y + TOP, STORAGE_W, PANEL_H);
        VanillaGui.panel(g, x + SIDE_X, y + TOP, SIDE_W, PANEL_H);
        drawTab(g, buildTabX, buildTabLabel(), new ItemStack(Items.SCAFFOLDING), buildTab, true);
        drawTab(g, goalTabX, goalTabLabel(), new ItemStack(Items.FILLED_MAP), !buildTab, true);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                VanillaGui.slot(g, x + slot.x, y + slot.y);
            }
        }
        if (buildTab) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            drawTower(g, ticks + partialTick);
            g.pose().popPose();
        }
    }

    /** A vanilla top tab: the selected one is drawn after the panel so it opens into it, the others behind. */
    private void drawTab(GuiGraphics g, int tabX, Component label, ItemStack icon, boolean selected, boolean afterPanel) {
        if (selected != afterPanel) {
            return;
        }
        int x = leftPos + tabX;
        int y = topPos + TOP - TAB_H;
        int w = tabX == buildTabX ? buildTabW : goalTabW;
        ResourceLocation sprite = selected ? TAB_SELECTED : TAB;
        g.blitSprite(sprite, 28, 32, 0, 0, x, y, 4, 32);
        g.blitSprite(sprite, 28, 32, 24, 0, x + w - 4, y, 4, 32);
        // the middle is one fill in the sprite's colours, not tiled pieces, so the label sits inside one shape
        int edge = selected ? 0 : 4;
        g.fill(x + 4, y + edge, x + w - 4, y + edge + 1, 0xFF000000);
        g.fill(x + 4, y + edge + 1, x + w - 4, y + edge + 3, 0xFFFFFFFF);
        g.fill(x + 4, y + edge + 3, x + w - 4, selected ? y + 32 : y + 28, selected ? VanillaGui.PANEL : 0xFF8B8B8B);
        if (!selected) {
            g.fill(x + 4, y + 28, x + w - 4, y + 29, 0xFF000000);
        }
        int top = selected ? y : y + 4;
        int h = selected ? TAB_H : TAB_H - 4;
        GuiLint.target("tab", x, top, w, h, label.getString());
        g.renderItem(icon, x + 6, top + (h - 16) / 2);
        g.drawString(font, label, x + 25, top + (h - 8) / 2 + 1, selected ? VanillaGui.LABEL : VanillaGui.STEP_ACTIVE, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean open = this.menu.blockEntity.deliveriesOpen();
        this.launchButton.active = open && !this.launchPacketSent && !this.menu.isMilestoneCompleted
                && this.menu.blockEntity.areRequirementsMet(this.menu.initialDetails);
        String launchTip = !open ? "closed" : launchBlocked() ? "missing" : "";
        if (!launchTip.equals(this.launchTip)) {
            this.launchTip = launchTip;
            this.launchButton.setTooltip(switch (launchTip) {
                case "closed" -> Tooltip.create(Component.translatable("gui.arffornia.space_elevator.launch_closed",
                        ElevatorPhases.name(ElevatorPhases.DELIVERY_PHASE)));
                case "missing" -> Tooltip.create(Component.translatable("gui.arffornia.space_elevator.launch_missing"));
                default -> null;
            });
        }
        int phase = this.menu.blockEntity.phase();
        this.buildButton.visible = buildTab && phase < ElevatorPhases.LAST && this.menu.blockEntity.stillNeeded().isEmpty();
        if (phase != this.tooltipPhase && phase < ElevatorPhases.LAST) {
            this.tooltipPhase = phase;
            this.buildButton.setTooltip(Tooltip.create(opensLine(phase + 1)));
        }
        super.render(g, mouseX, mouseY, partialTick);
        if (buildTab) {
            renderBuildTooltip(g, mouseX - leftPos, mouseY - topPos, mouseX, mouseY);
        }
        this.renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable("gui.arffornia.space_elevator.inventory"), 8, TOP + 6, VanillaGui.LABEL, false);
        g.drawString(font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, VanillaGui.LABEL, false);
        if (buildTab) {
            renderBuild(g);
        } else {
            renderGoal(g);
        }
    }

    /** Deliveries are open but the milestone's items are not all in the storage yet. */
    private boolean launchBlocked() {
        return this.menu.blockEntity.deliveriesOpen() && !this.launchPacketSent && !this.menu.isMilestoneCompleted
                && !this.menu.blockEntity.areRequirementsMet(this.menu.initialDetails);
    }

    private void renderGoal(GuiGraphics g) {
        if (launchBlocked()) {
            VanillaGui.badge(g, font, SpaceElevatorMenu.UNLOCKS_X - 1 + 72 - 5, BUTTON_Y - 5);
        }
        int x = SIDE_X + 8;
        ArfforniaApiDtos.MilestoneDetails details = this.menu.initialDetails;
        if (details == null) {
            g.drawString(font, fit(this.title, SIDE_W - 16), x, TOP + 8, VanillaGui.LABEL, false);
            return;
        }
        Component stage = Component.translatable("gui.arffornia.space_elevator.stage",
                details.stageNumber() != null
                        ? Component.translatable("gui.arffornia.space_elevator.stage_number", details.stageNumber())
                        : Component.translatable("gui.arffornia.space_elevator.stage_unknown"));
        g.drawString(font, stage, x, TOP + 7, VanillaGui.STEP_IDLE, false);
        Component name = fit(Component.translatable("gui.arffornia.space_elevator.milestone", details.name()), SIDE_W - 16);
        g.drawString(font, name, x, TOP + 19, VanillaGui.STEP_ACTIVE, false);
        g.drawString(font, Component.translatable("gui.arffornia.space_elevator.requirements"), x, TOP + 37, VanillaGui.LABEL, false);
        g.drawString(font, Component.translatable("gui.arffornia.space_elevator.unlocks"), SpaceElevatorMenu.UNLOCKS_X - 1, TOP + 37,
                VanillaGui.LABEL, false);
        for (int i = 0; i < Math.min(details.requirements().size(), 3); i++) {
            ArfforniaApiDtos.MilestoneRequirement req = details.requirements().get(i);
            Item item = SpaceElevatorBlockEntity.requiredItem(req.itemId());
            renderProgress(g, item == null ? 0 : this.menu.blockEntity.countItems(item), req.amount(), x, SpaceElevatorMenu.DETAILS_Y + i * 18,
                    SpaceElevatorMenu.UNLOCKS_X - 8);
        }
    }

    /** Cuts a name that does not fit with an ellipsis; milestone names come from the website and may run long. */
    private Component fit(Component text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        GuiLint.truncated(text.getString(), "label");
        String cut = font.plainSubstrByWidth(text.getString(), width - font.width("…"));
        return Component.translatable("gui.arffornia.ellipsis", cut);
    }

    private void renderBuild(GuiGraphics g) {
        int phase = this.menu.blockEntity.phase();
        if (phase >= ElevatorPhases.LAST) {
            g.drawString(font, Component.translatable("gui.arffornia.space_elevator.complete"), COST_X, TOP + 8, VanillaGui.STEP_DONE, false);
            List<FormattedCharSequence> lines = font.split(Component.translatable("gui.arffornia.space_elevator.complete_body"), RIGHT - COST_X);
            for (int i = 0; i < Math.min(lines.size(), 7); i++) {
                g.drawString(font, lines.get(i), COST_X, TOP + 22 + i * 10, VanillaGui.LABEL, false);
            }
            return;
        }
        int next = phase + 1;
        DiagramParts.step(g, font, Component.translatable("gui.arffornia.machine.step", next, ElevatorPhases.name(next)), COST_X, TOP + 8,
                this.menu.blockEntity.stillNeeded().isEmpty() ? StepState.ACTIVE : StepState.BLOCKED);
        List<ElevatorPhases.Cost> costs = ElevatorPhases.cost(next);
        for (int i = 0; i < costs.size(); i++) {
            ElevatorPhases.Cost cost = costs.get(i);
            int y = COST_Y + i * COST_H;
            g.renderItem(new ItemStack(cost.item()), COST_X, y);
            renderProgress(g, this.menu.blockEntity.countItems(cost.item()), cost.count(), COST_X, y, RIGHT);
        }
        for (int built = 1; built <= ElevatorPhases.LAST; built++) {
            int[] band = band(built);
            String number = Integer.toString(built);
            int colour = built <= next ? VanillaGui.STEP_ACTIVE : 0xFF303030;
            g.drawString(font, number, TOWER_X + TOWER_W - 2 - font.width(number), band[0] + (band[1] - 8) / 2, colour, false);
        }
        if (!this.menu.blockEntity.stillNeeded().isEmpty()) {
            renderMissing(g);
        }
    }

    /** In place of the Build button while blocks are missing: what is wrong and where to put them. */
    private void renderMissing(GuiGraphics g) {
        List<Component> lines = List.of(Component.translatable("gui.arffornia.space_elevator.missing"),
                Component.translatable("gui.arffornia.space_elevator.missing_fix"));
        VanillaGui.note(g, font, lines, TOWER_X, BUTTON_Y);
        VanillaGui.badge(g, font, TOWER_X + VanillaGui.noteWidth(font, lines) + 2, BUTTON_Y + 7);
    }

    /** Top and height of phase {@code phase}'s band in the tower drawing: the foundation at the bottom, the ring on top. */
    private static int[] band(int phase) {
        int ground = TOWER_Y + TOWER_H - 5;
        return switch (phase) {
            case ElevatorPhases.FOUNDATION -> new int[] {ground - 16, 16};
            case ElevatorPhases.TOWER -> new int[] {ground - 56, 40};
            default -> new int[] {TOWER_Y + 4, ground - 56 - TOWER_Y - 4};
        };
    }

    /** The tower drawn phase by phase: what stands in blocks, the phase to build dashed and filling, the rest dashed. */
    private void drawTower(GuiGraphics g, float t) {
        VanillaGui.inset(g, TOWER_X - 1, TOWER_Y - 1, TOWER_W + 2, TOWER_H + 2, 0xFF9DB9DA);
        int ground = TOWER_Y + TOWER_H - 5;
        VanillaGui.tile(g, VanillaGui.block("dirt"), TOWER_X, ground, TOWER_W, 5);
        g.fill(TOWER_X, ground, TOWER_X + TOWER_W, ground + 1, 0xFF5D8C3A);
        int phase = this.menu.blockEntity.phase();
        int cx = TOWER_X + TOWER_W / 2 - 4;
        for (int p = ElevatorPhases.FOUNDATION; p <= ElevatorPhases.LAST; p++) {
            int[] band = band(p);
            int w = p == ElevatorPhases.FOUNDATION ? 34 : p == ElevatorPhases.TOWER ? 10 : 26;
            int x = cx - w / 2;
            ResourceLocation texture = VanillaGui.block(p == ElevatorPhases.FOUNDATION ? "stone_bricks" : p == ElevatorPhases.TOWER ? "iron_block" : "copper_block");
            if (p <= phase) {
                VanillaGui.tile(g, texture, x, band[0], w, band[1]);
                g.renderOutline(x, band[0], w, band[1], 0xFF323232);
            } else {
                if (p == phase + 1) {
                    int rise = this.menu.blockEntity.stillNeeded().isEmpty() ? Math.round((t % 80F) / 80F * band[1]) : 0;
                    if (rise > 0) {
                        VanillaGui.tile(g, texture, x, band[0] + band[1] - rise, w, rise);
                    }
                }
                dashed(g, x, band[0], w, band[1], p == phase + 1 ? 0xFF303030 : 0xFF6A7C90);
            }
        }
        if (phase < ElevatorPhases.LAST && !this.menu.blockEntity.stillNeeded().isEmpty()) {
            int[] band = band(phase + 1);
            VanillaGui.blocked(g, TOWER_X + 2, band[0], TOWER_W - 4, band[1]);
        }
    }

    private static void dashed(GuiGraphics g, int x, int y, int w, int h, int colour) {
        for (int i = 0; i < w; i += 3) {
            g.fill(x + i, y, x + Math.min(i + 2, w), y + 1, colour);
            g.fill(x + i, y + h - 1, x + Math.min(i + 2, w), y + h, colour);
        }
        for (int i = 0; i < h; i += 3) {
            g.fill(x, y + i, x + 1, y + Math.min(i + 2, h), colour);
            g.fill(x + w - 1, y + i, x + w, y + Math.min(i + 2, h), colour);
        }
    }

    private void renderBuildTooltip(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        int phase = this.menu.blockEntity.phase();
        if (phase >= ElevatorPhases.LAST) {
            return;
        }
        boolean onTower = x >= TOWER_X && x < TOWER_X + TOWER_W && y >= TOWER_Y && y < TOWER_Y + TOWER_H;
        boolean onHeader = x >= COST_X && x < RIGHT && y >= TOP + 6 && y < COST_Y;
        if (onTower || onHeader) {
            g.renderTooltip(this.font, opensLine(phase + 1), mouseX, mouseY);
        }
        List<ElevatorPhases.Cost> costs = ElevatorPhases.cost(phase + 1);
        for (int i = 0; i < costs.size(); i++) {
            int top = COST_Y + i * COST_H;
            if (x >= COST_X && x < COST_X + 16 && y >= top && y < top + 16) {
                g.renderTooltip(this.font, new ItemStack(costs.get(i).item()), mouseX, mouseY);
            }
        }
    }

    /** "have/need" in green once met, red while short, with a bar under it, from the right of a 16 px icon. */
    private void renderProgress(GuiGraphics g, int have, int need, int x, int y, int right) {
        boolean done = have >= need;
        Component text = Component.translatable("gui.arffornia.progress_count", Math.min(have, need), need);
        int textX = x + 20;
        g.drawString(font, text, textX, y, done ? VanillaGui.STEP_DONE : VanillaGui.RED, false);
        int barW = right - textX;
        int barY = y + 10;
        g.fill(textX, barY, textX + barW, barY + 4, VanillaGui.SLOT_DARK);
        int filled = need > 0 ? Math.round((barW - 2) * Math.min(1F, have / (float) need)) : barW - 2;
        if (filled > 0) {
            g.fill(textX + 1, barY + 1, textX + 1 + filled, barY + 3, done ? 0xFF3C9A3C : 0xFFC03030);
        }
    }
}
