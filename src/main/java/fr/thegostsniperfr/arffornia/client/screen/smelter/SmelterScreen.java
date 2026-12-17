package fr.thegostsniperfr.arffornia.client.screen.smelter;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.mixin.SlotPositionAccessor;
import fr.thegostsniperfr.arffornia.client.screen.FluidGauge;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Smelter's screen: the kiln itself, opened in a cut, with the charge on the left, the firebox under it, the output
 * on the right and the player's inventory below. The real stacks sit where they are in the kiln (the ore in the dish,
 * the fuel on the coal bed, the ingots by the mould), each side label points at its part, and one sentence at the top
 * says what the kiln is doing or what stops it, with a marker on the part to fix. Fire, bath level and crust follow the
 * menu's synced numbers. A second tab shows the same numbers as figures.
 */
public class SmelterScreen extends AbstractContainerScreen<MachineMenu> {
    private static final String MODEL = "smelter_cutaway";
    private static final int PAD = 8;
    private static final int COLUMN = 58;
    private static final int HEADER = 32;
    private static final int TAB = 20;
    private static final int INVENTORY_H = 76;
    private static final float PITCH = 24;
    private static final float YAW = -24;
    private static final float WORK_LOOP = 8;
    /** The opening animation of the screen model, sampled at the eased progress of the configured length. */
    private static final float OPENING_LENGTH = 1;
    private static final float LABELS_FROM = 0.4F;
    private static final float SHELL_CARRY = 1.6F;
    private static final int TOP_CLEARANCE = 34;
    private static final int SIDEBAR_CLEARANCE = 72;
    private static final ItemStack GHOST_CHARGE = new ItemStack(Items.RAW_IRON);
    private static final ItemStack GHOST_FUEL = new ItemStack(Items.COAL);
    private static final int GHOST_VEIL = 0xB4140F1A;
    private static final int GHOST_VEIL_DARK_ITEM = 0x60C8BEDC;
    /** The danger red lifted to 5.3:1 on the panel, for small caption text (the token is 4:1). */
    private static final int FAULT_TEXT = 0xFFF26B6F;
    private static final int BACKDROP_TOP = 0xFF120D18;
    private static final int BACKDROP_FLOOR = 0xFF2A2133;
    private static final String[] MELT = {"loc_melt_1", "loc_melt_2", "loc_melt_3"};

    /** Set by the scene harness to shoot the opening at a fixed time; null in play. */
    @Nullable
    public static Float forcedOpenMillis;

    private static CutawayModel model;

    private float openingSeconds;
    private long openedAt;
    private boolean skipped;
    private long lastFrameNanos;
    private float workClock = 1;
    private int view;
    private int viewW;
    private int viewH;
    private int panelW;

    public SmelterScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static CutawayModel model() {
        if (model == null) {
            model = new CutawayModel(MODEL);
        }
        return model;
    }

    @Override
    protected void init() {
        // leave the top band to the icons other mods draw in the top-left corner, so the title is never under them
        viewH = Math.max(92, Math.min(190, height - (HEADER + 16 + INVENTORY_H + 10) - TOP_CLEARANCE));
        viewW = Math.max(140, Math.min(width - 2 * COLUMN - 4 * PAD - TAB - 8, Math.round(viewH * 1.45F)));
        panelW = 2 * COLUMN + 4 * PAD + viewW;
        imageWidth = panelW + TAB;
        imageHeight = HEADER + viewH + 16 + INVENTORY_H + 6;
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
        if (topPos < TOP_CLEARANCE && leftPos < SIDEBAR_CLEARANCE && width - imageWidth >= SIDEBAR_CLEARANCE) {
            // too tall to sit under the corner icons: sit beside them instead
            leftPos = SIDEBAR_CLEARANCE;
        }
        if (openedAt == 0) {
            openingSeconds = MachineMotion.takeOpeningSeconds();
            openedAt = Util.getMillis();
        }
        placeSlots();
    }

    private int rightColumn() {
        return PAD + COLUMN + PAD + viewW + PAD;
    }

    private int viewX() {
        return PAD + COLUMN + PAD;
    }

    private int inventoryY() {
        return HEADER + viewH + 16;
    }

    /** Charge on the left over the firebox, output on the right, the player's inventory under the kiln. */
    private void placeSlots() {
        var layout = menu.layout();
        int chargeX = PAD + (COLUMN - Math.min(3, layout.inputs()) * ArfKit.SLOT) / 2 + 1;
        for (int i = 0; i < layout.inputs(); i++) {
            move(menu.getSlot(i), chargeX + (i % 3) * ArfKit.SLOT, HEADER + 17 + (i / 3) * ArfKit.SLOT);
        }
        int outX = rightColumn() + (COLUMN - Math.min(2, layout.outputs()) * ArfKit.SLOT) / 2 + 1;
        for (int i = 0; i < layout.outputs(); i++) {
            move(menu.getSlot(layout.inputs() + i), outX + (i % 2) * ArfKit.SLOT, HEADER + 61 + (i / 2) * ArfKit.SLOT);
        }
        int machineSlots = layout.size() + (menu.hasFuel() ? 1 : 0);
        if (menu.hasFuel()) {
            move(menu.getSlot(layout.size()), PAD + (COLUMN - ArfKit.SLOT) / 2 + 1, HEADER + 61);
        }
        int invX = (panelW - 9 * ArfKit.SLOT) / 2 + 1;
        for (int i = 0; i < 36; i++) {
            Slot slot = menu.getSlot(machineSlots + i);
            int row = i / 9;
            move(slot, invX + (i % 9) * ArfKit.SLOT, inventoryY() + (row < 3 ? row * ArfKit.SLOT : 58));
        }
        inventoryLabelX = invX - 1;
        inventoryLabelY = inventoryY() - 11;
    }

    private static void move(Slot slot, int x, int y) {
        ((SlotPositionAccessor) slot).arffornia$setX(x);
        ((SlotPositionAccessor) slot).arffornia$setY(y);
    }

    private SmelterState state() {
        boolean chargeEmpty = true;
        for (int i = 0; i < menu.layout().inputs(); i++) {
            chargeEmpty &= menu.getSlot(i).getItem().isEmpty();
        }
        int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
        // a tar batch needs room in the tank, so any tar in it may be what blocks: the sentence then names both fixes
        boolean tarInTank = menu.hasTank() && capacity > 0 && menu.data().get(MachineData.FLUID_AMOUNT) > 0;
        return new SmelterState(MachineData.status(menu.data()), menu.data().get(MachineData.PROGRESS), menu.data().get(MachineData.BURN), chargeEmpty,
                menu.hasFuel(), tarInTank);
    }

    /** 0 closed .. 1 open. */
    private float opening() {
        if (skipped || openingSeconds <= 0) {
            return 1;
        }
        float elapsed = forcedOpenMillis != null ? forcedOpenMillis : Util.getMillis() - openedAt;
        return Math.min(1, Math.max(0, elapsed / (openingSeconds * 1000)));
    }

    private static float ease(float k) {
        float rest = 1 - k;
        return 1 - rest * rest * rest;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        skipped = true;
        int tabX = leftPos + panelW;
        for (int i = 0; i < 2; i++) {
            int tabY = topPos + HEADER + i * (TAB + 4);
            if (mouseX >= tabX && mouseX < tabX + TAB && mouseY >= tabY && mouseY < tabY + TAB) {
                view = i;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        skipped = true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        skipped = true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float frameMs = lastFrameNanos == 0 ? 16 : (now - lastFrameNanos) / 1e6F;
        lastFrameNanos = now;
        MachineMotion.frame(frameMs);
        float seconds = Math.min(0.1F, frameMs / 1000);
        SmelterState state = state();
        if (state.running() && MachineMotion.level() != ClientConfig.MachineMotion.STATIC) {
            workClock = (workClock + seconds) % WORK_LOOP;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        int tabX = leftPos + panelW;
        for (int i = 0; i < 2; i++) {
            int tabY = topPos + HEADER + i * (TAB + 4);
            if (mouseX >= tabX && mouseX < tabX + TAB && mouseY >= tabY && mouseY < tabY + TAB) {
                graphics.renderTooltip(font, Component.translatable(i == 0 ? "gui.arffornia.smelter.tab.kiln" : "gui.arffornia.smelter.tab.numbers"),
                        mouseX, mouseY);
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(graphics, leftPos, topPos, panelW, imageHeight);
        ArfKit.slots(graphics, leftPos, topPos, menu.slots);
        for (int i = 0; i < menu.layout().inputs(); i++) {
            ghost(graphics, menu.getSlot(i), GHOST_CHARGE, GHOST_VEIL);
        }
        if (menu.hasFuel()) {
            // coal is near black: a lighter veil keeps it as visible as the faded ore
            ghost(graphics, menu.getSlot(menu.layout().size()), GHOST_FUEL, GHOST_VEIL_DARK_ITEM);
        }
        drawTabs(graphics, mouseX, mouseY);
        int vx = leftPos + viewX();
        int vy = topPos + HEADER;
        ArfKit.well(graphics, vx, vy, viewW, viewH);
        if (view == 0) {
            renderKiln(graphics, partialTick, vx, vy);
        } else {
            renderNumbers(graphics, vx, vy);
        }
    }

    /** A faded picture of what goes in an empty slot, so a new player sees ore on the left and coal in the firebox. */
    private void ghost(GuiGraphics graphics, Slot slot, ItemStack hint, int veil) {
        if (slot.hasItem()) {
            return;
        }
        int x = leftPos + slot.x;
        int y = topPos + slot.y;
        graphics.renderFakeItem(hint, x, y);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.fill(x, y, x + 16, y + 16, veil);
        graphics.pose().popPose();
    }

    private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        int tabX = leftPos + panelW;
        for (int i = 0; i < 2; i++) {
            int tabY = topPos + HEADER + i * (TAB + 4);
            boolean hover = mouseX >= tabX && mouseX < tabX + TAB && mouseY >= tabY && mouseY < tabY + TAB;
            // the raised fill of the open tab needs the lighter border to keep 3:1
            int border = view == i || hover ? ArfTokens.PLUM_300 : ArfKit.CONTROL_BORDER;
            int fill = view == i ? ArfTokens.SURFACE_RAISED : ArfTokens.SURFACE;
            ArfKit.framed(graphics, tabX - 1, tabY, TAB + 1, TAB, 0, ArfKit.CUT, ArfKit.CUT, 0, border, fill);
            GuiLint.box(graphics, "tab", tabX - 1, tabY, TAB + 1, TAB, border, fill, "", true);
            if (view == i) {
                graphics.fill(tabX - 1, tabY + 2, tabX + 1, tabY + TAB - 2, ArfTokens.ACCENT);
            }
            int ink = view == i ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED;
            int cx = tabX + TAB / 2;
            int cy = tabY + TAB / 2;
            if (i == 0) {
                // a kiln: a stepped dome on a base
                graphics.fill(cx - 6, cy + 1, cx + 6, cy + 5, ink);
                graphics.fill(cx - 4, cy - 2, cx + 4, cy + 1, ink);
                graphics.fill(cx - 2, cy - 5, cx + 2, cy - 2, ink);
                graphics.fill(cx - 1, cy + 2, cx + 1, cy + 5, view == i ? ArfTokens.SURFACE_RAISED : ArfTokens.SURFACE);
            } else {
                // figures: three lines of a list
                for (int line = 0; line < 3; line++) {
                    graphics.fill(cx - 6, cy - 5 + line * 4, cx - 4, cy - 3 + line * 4, ink);
                    graphics.fill(cx - 2, cy - 5 + line * 4, cx + 6 - line * 2, cy - 3 + line * 4, ink);
                }
            }
        }
    }

    // ------------------------------------------------------------------ the kiln

    private void renderKiln(GuiGraphics graphics, float partialTick, int vx, int vy) {
        CutawayModel geo = model();
        SmelterState state = state();
        float k = opening();
        float eased = ease(k);
        boolean live = MachineMotion.level() != ClientConfig.MachineMotion.STATIC;

        geo.resetPoses();
        geo.sample("working", live ? workClock : 1);
        boolean burning = state.burning();
        for (String bone : new String[]{"fire", "flames", "fire_l", "fire_r"}) {
            geo.pose(bone).hidden = !burning;
        }
        for (String bone : new String[]{"stream", "ingot_hot", "slag_drip"}) {
            geo.pose(bone).hidden = !state.running();
        }
        float level = state.bathLevel();
        CutawayModel.Pose bath = geo.pose("bath");
        bath.sx = bath.sz = 1;
        bath.sy = Math.max(0.12F, level);
        bath.hidden = level <= 0.02F;
        CutawayModel.Pose crust = geo.pose("crust");
        crust.sx = crust.sy = crust.sz = 1;
        crust.hidden = !state.frozen();
        geo.sample("opening", eased * OPENING_LENGTH);
        for (String half : new String[]{"shell_l", "shell_r"}) {
            CutawayModel.Pose shell = geo.pose(half);
            // the model parts the halves 30 px; the screen carries them on out of the frame, where they are dropped
            shell.x *= SHELL_CARRY;
            float left = Math.min(1, (1 - eased) / 0.6F);
            shell.sx = shell.sy = shell.sz = left;
            shell.hidden = k >= 1 || left <= 0.01F;
        }

        graphics.flush();
        ArfKit.scissor(graphics, vx + 1, vy + 1, vx + viewW - 1, vy + viewH - 1);
        // a dim backdrop with a lighter floor band, so the kiln stands in a room rather than in a black box
        graphics.fillGradient(vx + 1, vy + 1, vx + viewW - 1, vy + viewH - 1, BACKDROP_TOP, BACKDROP_FLOOR);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // the model spans about 4 blocks across with its tap and mould, 3 high with the hopper; the camera settles as it opens
        float scale = kilnScale() * (0.92F + 0.08F * eased);
        pose.translate(vx + viewW / 2F, vy + viewH * 0.5F, 250);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(YAW));
        pose.translate(-0.5F, -0.51F - 1.3F, -0.5F);
        Lighting.setupForEntityInInventory();
        geo.render(pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, partialTick);
        graphics.flush();
        for (int i = 0; i < Math.min(3, menu.layout().inputs()); i++) {
            itemAt(graphics, geo, MELT[i], menu.getSlot(i).getItem(), 0.34F);
        }
        if (menu.hasFuel()) {
            itemAt(graphics, geo, "loc_fuel", menu.getSlot(menu.layout().size()).getItem(), 0.42F);
        }
        if (menu.layout().outputs() > 0) {
            itemAt(graphics, geo, "loc_output", menu.getSlot(menu.layout().inputs()).getItem(), 0.42F);
        }
        if (menu.layout().outputs() > 1) {
            itemAt(graphics, geo, "loc_mould", menu.getSlot(menu.layout().inputs() + 1).getItem(), 0.32F);
        }
        graphics.flush();
        pose.popPose();
        Lighting.setupFor3DItems();
        graphics.disableScissor();
    }

    /** GUI px per block: the open kiln with its tap and mould is about 3.4 blocks wide and 3.6 high in this view. */
    private float kilnScale() {
        return Math.min(viewW / 3.6F, viewH / 3.7F);
    }

    private void itemAt(GuiGraphics graphics, CutawayModel geo, String locator, ItemStack stack, float size) {
        Vector3f point = geo.locator(locator);
        if (stack.isEmpty() || point == null) {
            return;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        Matrix4f m = pose.last().pose();
        // a flat icon facing the player, like a slot, standing on its part: crisp at every scale
        double guiScale = minecraft.getWindow().getGuiScale();
        float scale = (float) (Math.max(1, Math.round(kilnScale() * size * guiScale / 16)) * 16 / guiScale);
        m.identity().translate(Math.round(point.x), Math.round(point.y - scale / 2), point.z + 20);
        m.scale(scale, -scale, scale);
        pose.last().normal().identity();
        Lighting.setupForFlatItems();
        minecraft.getItemRenderer().renderStatic(stack, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose,
                graphics.bufferSource(), minecraft.level, 0);
        pose.popPose();
    }

    // ------------------------------------------------------------------ the figures tab

    private void renderNumbers(GuiGraphics graphics, int vx, int vy) {
        SmelterState state = state();
        int x = vx + PAD;
        int y = vy + PAD;
        int width = viewW - 2 * PAD;
        y = figure(graphics, x, y, width, "gui.arffornia.smelter.numbers.progress", Math.round(state.bathLevel() * 100));
        if (menu.hasFuel()) {
            y = figure(graphics, x, y, width, "gui.arffornia.smelter.numbers.fire", Math.round(Math.min(1, state.burn() / 1000F) * 100));
        }
        if (menu.hasTank()) {
            int amount = menu.data().get(MachineData.FLUID_AMOUNT);
            int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
            ArfKit.text(graphics, Component.translatable("gui.arffornia.smelter.numbers.tank", amount, capacity), ArfKit.Font.BODY, ArfKit.BODY, x, y,
                    ArfTokens.TEXT, TutorialPaint.Align.LEFT);
            Fluid fluid = BuiltInRegistries.FLUID.byId(menu.data().get(MachineData.FLUID_ID));
            FluidGauge.render(graphics, x, y + 14, Math.min(width, 120), 12, fluid, amount, capacity);
        }
    }

    private static int figure(GuiGraphics graphics, int x, int y, int width, String key, int percent) {
        ArfKit.text(graphics, Component.translatable(key, percent), ArfKit.Font.BODY, ArfKit.BODY, x, y, ArfTokens.TEXT, TutorialPaint.Align.LEFT);
        ArfKit.progress(graphics, x, y + 13, Math.min(width, 120), 6, percent / 100F);
        return y + 26;
    }

    // ------------------------------------------------------------------ labels

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        SmelterState state = state();
        graphics.pose().pushPose();
        // above the kiln and its items (the model reaches about z 350), below vanilla tooltips (400)
        graphics.pose().translate(0, 0, 360);
        ArfKit.containerTitle(graphics, title, PAD, 5, panelW - 2 * PAD);
        Component sentence = sentence(state);
        int mood = switch (state.mood()) {
            case RUNNING -> ArfTokens.TEXT;
            case BLOCKED -> ArfTokens.STATE_DANGER;
            case WAITING -> ArfTokens.PLUM_500;
        };
        ArfKit.polygon(graphics, mood, PAD + 3, 18, PAD + 6, 21, PAD + 3, 24, PAD, 21);
        ArfKit.text(graphics, sentence, ArfKit.Font.BODY, ArfKit.BODY, PAD + 10, 16, ArfTokens.TEXT, TutorialPaint.Align.LEFT);

        SmelterState.Part fault = state.fault();
        caption(graphics, PAD, HEADER + 4, "gui.arffornia.smelter.part.charge", fault == SmelterState.Part.CHARGE);
        caption(graphics, rightColumn(), HEADER + 48, "gui.arffornia.smelter.part.output", fault == SmelterState.Part.OUTPUT);
        if (menu.hasFuel()) {
            caption(graphics, PAD, HEADER + 48, "gui.arffornia.smelter.part.firebox", fault == SmelterState.Part.FIREBOX);
            ArfKit.text(graphics, Component.translatable(state.fireKey()), ArfKit.Font.LABEL, ArfKit.CAPTION,
                    PAD + COLUMN / 2F, HEADER + 82, ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
        }
        // the bath sits above the output, as in the kiln: the leaders to the dish and to the tap then never cross
        caption(graphics, rightColumn(), HEADER + 4, "gui.arffornia.smelter.part.bath", false);
        Component bath = state.bathLevel() <= 0.02F ? Component.translatable("gui.arffornia.smelter.bath.empty")
                : state.frozen() ? Component.translatable("gui.arffornia.smelter.bath.frozen", Math.round(state.bathLevel() * 100))
                : Component.translatable("gui.arffornia.smelter.bath.level", Math.round(state.bathLevel() * 100));
        ArfKit.text(graphics, bath, ArfKit.Font.BODY, ArfKit.BODY, rightColumn() + COLUMN / 2F, HEADER + 18, ArfTokens.TEXT, TutorialPaint.Align.CENTER);
        ArfKit.progress(graphics, rightColumn() + 6, HEADER + 32, COLUMN - 12, 4, state.bathLevel());
        if (state.frozen() && state.bathLevel() > 0) {
            // set metal: the same bar, its molten orange turned grey
            float fill = Math.max(4, (COLUMN - 14) * state.bathLevel());
            graphics.fill(rightColumn() + 7, HEADER + 33, rightColumn() + 7 + Math.round(fill), HEADER + 35, ArfTokens.TEXT_MUTED);
        }
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 9 * ArfKit.SLOT);
        if (view == 0 && opening() >= LABELS_FROM) {
            leaders(graphics, state, fault);
        }
        graphics.pose().popPose();
    }

    private Component sentence(SmelterState state) {
        String key = state.sentenceKey();
        if (state.running()) {
            ItemStack charge = ItemStack.EMPTY;
            for (int i = 0; i < menu.layout().inputs() && charge.isEmpty(); i++) {
                charge = menu.getSlot(i).getItem();
            }
            Component named = Component.translatable(key, charge.getHoverName());
            if (!charge.isEmpty() && ArfKit.width(named, ArfKit.Font.BODY, ArfKit.BODY) <= panelW - 2 * PAD - 10) {
                return named;
            }
            return Component.translatable("gui.arffornia.smelter.state.melting_short");
        }
        return Component.translatable(key);
    }

    private void caption(GuiGraphics graphics, int x, int y, String key, boolean fault) {
        ArfKit.text(graphics, Component.translatable(key), ArfKit.Font.LABEL, ArfKit.CAPTION, x + COLUMN / 2F, y,
                fault ? FAULT_TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
    }

    /** A thin line from each column label to its part in the kiln; the part that stops the machine gets a red marker. */
    private void leaders(GuiGraphics graphics, SmelterState state, SmelterState.Part fault) {
        CutawayModel geo = model();
        int left = viewX() + 1;
        int right = viewX() + viewW - 1;
        leader(graphics, geo, "loc_melt_1", PAD + COLUMN, left, HEADER + 9, fault == SmelterState.Part.CHARGE);
        if (menu.hasFuel()) {
            leader(graphics, geo, "loc_fuel", PAD + COLUMN, left, HEADER + 53, fault == SmelterState.Part.FIREBOX);
        }
        leader(graphics, geo, "loc_output", rightColumn(), right, HEADER + 53, fault == SmelterState.Part.OUTPUT);
        if (state.bathLevel() > 0.02F) {
            leader(graphics, geo, "loc_melt_3", rightColumn(), right, HEADER + 9, false);
        }
    }

    /** A tick from the caption to the viewport's edge, then a straight line to the part. */
    private void leader(GuiGraphics graphics, CutawayModel geo, String locator, float captionX, float edgeX, float fromY, boolean fault) {
        Vector3f at = geo.locator(locator);
        if (at == null) {
            return;
        }
        float tx = Math.max(viewX() + 2, Math.min(viewX() + viewW - 2, at.x - leftPos));
        float ty = Math.max(HEADER + 2, Math.min(HEADER + viewH - 2, at.y - topPos));
        int colour = fault ? ArfTokens.STATE_DANGER : 0xB0ECE6F5;
        ArfKit.stroke(graphics, colour, captionX, fromY, edgeX, fromY, 1);
        ArfKit.stroke(graphics, colour, edgeX, fromY, tx, ty, 1);
        float r = fault ? 4 : 2;
        ArfKit.polygon(graphics, colour, tx, ty - r, tx + r, ty, tx, ty + r, tx - r, ty);
        if (fault) {
            ArfKit.polygon(graphics, ArfTokens.PLUM_50, tx, ty - 1.5F, tx + 1.5F, ty, tx, ty + 1.5F, tx - 1.5F, ty);
        }
    }

    @Override
    public void removed() {
        super.removed();
        lastFrameNanos = 0;
    }

    /** Opens on the figures tab (gui-lint shoots it). */
    public void showFigures() {
        view = 1;
    }

    public static boolean isSmelter(MachineMenu menu) {
        return MachineTypes.SMELTER.id().equals(menu.machineId());
    }
}
