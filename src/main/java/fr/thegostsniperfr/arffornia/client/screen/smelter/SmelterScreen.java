package fr.thegostsniperfr.arffornia.client.screen.smelter;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.Keybindings;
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
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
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
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import fr.thegostsniperfr.arffornia.machine.RedstoneMode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.AABB;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import org.lwjgl.opengl.GL11;
import org.joml.Vector3f;

/**
 * The Smelter's screen: the kiln itself, opened in a cut, with the charge on the left, the firebox under it, the output
 * on the right and the player's inventory below. The real stacks sit where they are in the kiln (the ore in the dish,
 * the fuel on the coal bed, the ingots by the mould), a side label points at its part under the mouse, and one sentence
 * at the top says what the kiln is doing or what stops it, with a marker on the part to fix. Fire, bath level and crust follow the
 * menu's synced numbers. A second tab shows the same numbers as figures.
 * <p>
 * Each open plays one arrival ({@link EntryTimeline}, chosen in the client config or with the arrival key in the screen),
 * skipped by any key, click or scroll; the kiln never opens its shell on screen. While it runs, the charge dropped into
 * the dish and each ingot cast are shown moving on the model, and the time left on the batch is shown once measured.
 */
public class SmelterScreen extends AbstractContainerScreen<MachineMenu> {
    private static final String MODEL = "smelter";
    private static final int PAD = 8;
    private static final int COLUMN = 58;
    private static final int HEADER = 32;
    private static final int TAB = 20;
    private static final int INVENTORY_H = 76;
    private static final float PITCH = 24;
    private static final float YAW = -24;
    private static final float WORK_LOOP = 8;
    private static final int FLOW_MS = 450;
    /** The model point the view centres: the kiln's middle, 1.3 blocks over its floor centre. */
    private static final Vector3f PIVOT = new Vector3f(0, 1.3F, 0);
    private static final Vector3f WORLD_LIGHT_0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize();
    private static final Vector3f WORLD_LIGHT_1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private static final Vector3f INVENTORY_LIGHT_0 = new Vector3f(0.2F, -1.0F, 1.0F).normalize();
    private static final Vector3f INVENTORY_LIGHT_1 = new Vector3f(-0.2F, -1.0F, 0.0F).normalize();
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter_screen_glow");
    private static final int GLOW_SIZE = 64;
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

    /** Set by the scene harness to shoot the arrival at a fixed time since the open; null in play. */
    @Nullable
    public static Float forcedOpenMillis;

    private static CutawayModel model;
    private static boolean glowReady;

    /** The world block whose model the arrival lifts out of the world: the world does not draw it meanwhile. */
    @Nullable
    private static BlockPos lifted;

    private boolean arrives;
    @Nullable
    private ArrivalCamera arrival;
    private final Quaternionf blockTurn = new Quaternionf();
    private int worldLight = LightTexture.FULL_BRIGHT;
    private float drawScale;
    private EntryTimeline.Frame frame = EntryTimeline.SETTLED;
    private float entryT = 1;
    private long openedAt;
    private boolean skipped;
    private final float[] spark = new float[3];
    private final BatchClock batch = new BatchClock();
    private int chargeSeen = -1;
    private int outputSeen = -1;
    private long dropAt = -FLOW_MS;
    private long castAt = -FLOW_MS;
    private ItemStack dropping = ItemStack.EMPTY;
    private ItemStack casting = ItemStack.EMPTY;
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
        placeSlots();
        if (openedAt == 0) {
            startEntry();
        }
    }

    private void startEntry() {
        arrives = MachineMotion.arrival();
        arrival = arrives ? arrivalCamera() : null;
        lifted = arrival != null ? menu.pos() : null;
        openedAt = Util.getMillis();
        skipped = false;
    }

    /** Whether the world must not draw the machine at {@code pos}: the arrival has lifted its model into the screen. */
    public static boolean liftedOutOfWorld(BlockPos pos) {
        return pos.equals(lifted);
    }

    /**
     * The arrival's camera, from the world camera as the player last saw the block (its turn, place and lens) to this
     * screen's view of the model; null when the world view is unknown or the block is not in front of the camera.
     * The model is placed as the world draws the machine ({@code MultiblockMachineRenderer}): at the floor centre of
     * the structure, turned with the controller's facing.
     */
    @Nullable
    private ArrivalCamera arrivalCamera() {
        Camera camera = minecraft.gameRenderer.getMainCamera();
        float lens = MachineMotion.worldLens();
        if (minecraft.level == null || !camera.isInitialized() || Float.isNaN(lens)
                || !(minecraft.level.getBlockEntity(menu.pos()) instanceof MultiblockMachineBlockEntity machine) || machine.parts().isEmpty()) {
            return null;
        }
        Direction facing = machine.getBlockState().getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(Direction.SOUTH);
        AABB bounds = machine.bounds();
        Vec3 centre = bounds.getCenter();
        Vec3 eye = camera.getPosition();
        Quaternionf view = camera.rotation().conjugate(new Quaternionf());
        blockTurn.rotationY((float) Math.toRadians(-facing.toYRot()));
        Vector3f origin = view.transform(new Vector3f((float) (centre.x - eye.x), (float) (bounds.minY - eye.y), (float) (centre.z - eye.z)));
        if (view.transform(new Vector3f(PIVOT)).add(origin).z > -0.3F) {
            return null;
        }
        worldLight = LevelRenderer.getLightColor(minecraft.level, menu.pos());
        return new ArrivalCamera(new Quaternionf(view).mul(blockTurn), origin, height / 2F * lens, width, height, guiTurn(), PIVOT, kilnScale(),
                leftPos + viewX() + viewW / 2F, topPos + HEADER + viewH * 0.5F);
    }

    /** The screen's turn of the model: seen from the front right, from above. */
    private static Quaternionf guiTurn() {
        return new Quaternionf().rotationX((float) Math.toRadians(PITCH)).rotateY((float) Math.toRadians(YAW));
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

    /** The share of the arrival played, 1 once it ended, was skipped or is not played. */
    private float entryProgress() {
        if (skipped || !arrives) {
            return 1;
        }
        float elapsed = forcedOpenMillis != null ? forcedOpenMillis : Util.getMillis() - openedAt;
        return Math.min(1, Math.max(0, elapsed / (EntryTimeline.SECONDS * 1000)));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!skipped && !frame.settled()) {
            // the slots are not where they will be yet: this click only skips the arrival
            skipped = true;
            return true;
        }
        skipped = true;
        int tabX = leftPos + panelW;
        for (int i = 0; i < 2; i++) {
            int tabY = topPos + HEADER + i * (TAB + 4);
            if (mouseX >= tabX && mouseX < tabX + TAB && mouseY >= tabY && mouseY < tabY + TAB) {
                view = i;
                return true;
            }
        }
        if (overRedstone(mouseX, mouseY)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MachineMenu.CYCLE_REDSTONE);
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            return true;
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
        entryT = entryProgress();
        frame = arrives ? EntryTimeline.at(entryT) : EntryTimeline.SETTLED;
        if (frame.settled()) {
            lifted = null;
        }
        watchFlow(state);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        partTooltip(graphics, state, mouseX, mouseY);
        int tabX = leftPos + panelW;
        for (int i = 0; i < 2; i++) {
            int tabY = topPos + HEADER + i * (TAB + 4);
            if (mouseX >= tabX && mouseX < tabX + TAB && mouseY >= tabY && mouseY < tabY + TAB) {
                graphics.renderTooltip(font, Component.translatable(i == 0 ? "gui.arffornia.smelter.tab.kiln" : "gui.arffornia.smelter.tab.numbers"),
                        mouseX, mouseY);
            }
        }
        if (overRedstone(mouseX, mouseY)) {
            RedstoneMode mode = MachineData.redstone(menu.data());
            graphics.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.arffornia.machine.redstone", Component.translatable(mode.translationKey())),
                    Component.translatable(mode.translationKey() + ".tip").withStyle(ChatFormatting.GRAY),
                    Component.translatable("gui.arffornia.machine.redstone.click").withStyle(ChatFormatting.DARK_GRAY)), mouseX, mouseY);
        }
    }

    /** The world behind darkens with the arrival, as far as vanilla's container backdrop at its end. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (frame.dim() > 0.01F) {
            graphics.fillGradient(0, 0, width, height, fade(0xC0101010, frame.dim()), fade(0xD0101010, frame.dim()));
        }
        renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        boolean chromeFades = frame.chrome() < 1;
        if (chromeFades) {
            graphics.setColor(1, 1, 1, frame.chrome());
        }
        ArfKit.panel(graphics, leftPos, topPos, panelW, imageHeight);
        for (Slot slot : menu.slots) {
            ArfKit.slot(graphics, leftPos + slot.x, topPos + slot.y);
        }
        if (frame.settled()) {
            for (int i = 0; i < menu.layout().inputs(); i++) {
                ghost(graphics, menu.getSlot(i), GHOST_CHARGE, GHOST_VEIL);
            }
            if (menu.hasFuel()) {
                // coal is near black: a lighter veil keeps it as visible as the faded ore
                ghost(graphics, menu.getSlot(menu.layout().size()), GHOST_FUEL, GHOST_VEIL_DARK_ITEM);
            }
        }
        drawTabs(graphics, mouseX, mouseY);
        int vx = leftPos + viewX();
        int vy = topPos + HEADER;
        ArfKit.well(graphics, vx, vy, viewW, viewH);
        if (chromeFades) {
            graphics.setColor(1, 1, 1, 1);
        }
        if (view == 0) {
            renderKiln(graphics, partialTick, vx, vy);
        } else {
            renderNumbers(graphics, vx, vy);
        }
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        if (frame.chrome() >= 0.6F) {
            super.renderSlot(graphics, slot);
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

    private int redstoneY() {
        return topPos + HEADER + 2 * (TAB + 4) + 6;
    }

    private boolean overRedstone(double mouseX, double mouseY) {
        int x = leftPos + panelW;
        return frame.settled() && mouseX >= x && mouseX < x + TAB && mouseY >= redstoneY() && mouseY < redstoneY() + TAB;
    }

    /** The redstone mode button under the tabs: a dust cross, grey when ignored, red when a signal matters, struck through for "without". */
    private void drawRedstone(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos + panelW;
        int y = redstoneY();
        boolean hover = overRedstone(mouseX, mouseY);
        int border = hover ? ArfTokens.PLUM_300 : ArfKit.CONTROL_BORDER;
        ArfKit.framed(graphics, x - 1, y, TAB + 1, TAB, 0, ArfKit.CUT, ArfKit.CUT, 0, border, ArfTokens.SURFACE);
        GuiLint.box(graphics, "button", x - 1, y, TAB + 1, TAB, border, ArfTokens.SURFACE, "", true);
        RedstoneMode mode = MachineData.redstone(menu.data());
        int dust = mode == RedstoneMode.IGNORED ? ArfTokens.TEXT_MUTED : ArfTokens.STATE_DANGER;
        int cx = x + TAB / 2;
        int cy = y + TAB / 2;
        graphics.fill(cx - 6, cy - 1, cx + 6, cy + 1, dust);
        graphics.fill(cx - 1, cy - 6, cx + 1, cy + 6, dust);
        graphics.fill(cx - 2, cy - 2, cx + 2, cy + 2, dust);
        if (mode == RedstoneMode.ACTIVE_WITHOUT_SIGNAL) {
            ArfKit.stroke(graphics, ArfTokens.TEXT, cx - 6, cy + 6, cx + 6, cy - 6, 1.5F);
        }
    }

    private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        drawRedstone(graphics, mouseX, mouseY);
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
        boolean live = MachineMotion.level() != ClientConfig.MachineMotion.STATIC;

        geo.resetPoses();
        geo.sample("working", live ? workClock : 1);
        boolean burning = state.burning();
        for (String bone : new String[]{"fire", "flames", "fire_l", "fire_r"}) {
            CutawayModel.Pose fire = geo.pose(bone);
            fire.hidden = !burning || frame.flame() <= 0.02F;
            fire.sy *= frame.flame();
        }
        for (String bone : new String[]{"stream", "ingot_hot", "slag_drip"}) {
            geo.pose(bone).hidden = !state.running();
        }
        float level = state.bathLevel() * frame.bath();
        CutawayModel.Pose bath = geo.pose("bath");
        bath.sx = bath.sz = 1;
        bath.sy = Math.max(0.12F, level);
        bath.hidden = level <= 0.02F;
        CutawayModel.Pose crust = geo.pose("crust");
        crust.sx = crust.sy = crust.sz = 1;
        crust.hidden = !state.frozen();
        // the screen shows the kiln cut open from the first frame: the shell halves are never drawn
        geo.pose("shell_l").hidden = true;
        geo.pose("shell_r").hidden = true;
        int tint = tint(frame, burning);
        geo.tint(tint);

        graphics.flush();
        // the arrival starts where the block was in the world: the kiln is clipped to its view only once it is in it
        boolean travelling = arrival != null && frame.travel() < 1;
        if (!travelling) {
            ArfKit.scissor(graphics, vx + 1, vy + 1, vx + viewW - 1, vy + viewH - 1);
        }
        // a dim backdrop with a lighter floor band, so the kiln stands in a room rather than in a black box
        graphics.fillGradient(vx + 1, vy + 1, vx + viewW - 1, vy + viewH - 1, fade(BACKDROP_TOP, frame.chrome()), fade(BACKDROP_FLOOR, frame.chrome()));
        if (travelling) {
            renderTravelling(graphics, geo, partialTick, tint);
            heat(graphics, geo);
            return;
        }
        drawScale = kilnScale();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // the model spans about 4 blocks across with its tap and mould, 3 high with the hopper
        float scale = kilnScale();
        pose.translate(vx + viewW / 2F, vy + viewH * 0.5F, ArrivalCamera.DEPTH);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(YAW));
        pose.translate(-0.5F, -0.51F - PIVOT.y, -0.5F);
        Lighting.setupForEntityInInventory();
        geo.render(pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, partialTick);
        graphics.flush();
        // the real stacks appear once the panel is there
        if (frame.chrome() >= 0.6F) {
            for (int i = 0; i < Math.min(3, menu.layout().inputs()); i++) {
                itemAt(graphics, geo.locator(MELT[i]), menu.getSlot(i).getItem(), 0.34F);
            }
            if (menu.hasFuel()) {
                itemAt(graphics, geo.locator("loc_fuel"), menu.getSlot(menu.layout().size()).getItem(), 0.42F);
            }
            if (menu.layout().outputs() > 0) {
                itemAt(graphics, geo.locator("loc_output"), menu.getSlot(menu.layout().inputs()).getItem(), 0.42F);
            }
            if (menu.layout().outputs() > 1) {
                itemAt(graphics, geo.locator("loc_mould"), menu.getSlot(menu.layout().inputs() + 1).getItem(), 0.32F);
            }
            flow(graphics, geo);
        }
        graphics.flush();
        pose.popPose();
        Lighting.setupFor3DItems();
        heat(graphics, geo);
        graphics.disableScissor();
    }

    /**
     * The kiln through the arrival's camera: the GUI's projection gets the camera's lens in front of it for this draw,
     * the world's light on the block fades to the screen's full light, and the world's two sun directions turn into the
     * screen's. The front wall, drawn by the world, melts away in a second, see-through pass. The depth is cleared around
     * the draw, so the model, nearer than any GUI layer at the start, neither cuts nor is cut by the panel.
     */
    private void renderTravelling(GuiGraphics graphics, CutawayModel geo, float partialTick, int tint) {
        arrival.at(frame.travel());
        drawScale = arrival.scale;
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix())
                .mul(graphics.pose().last().pose()).mul(arrival.lens);
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        float toScreen = frame.travel();
        RenderSystem.setShaderLights(light(WORLD_LIGHT_0, INVENTORY_LIGHT_0, toScreen), light(WORLD_LIGHT_1, INVENTORY_LIGHT_1, toScreen));
        PoseStack pose = new PoseStack();
        pose.last().pose().set(arrival.model).translate(-0.5F, -0.51F, -0.5F);
        pose.last().normal().set(arrival.normal);
        int packedLight = towardsFullLight(worldLight, 1 - frame.worldLight());
        geo.render(pose, graphics.bufferSource(), packedLight, partialTick);
        graphics.flush();
        if (frame.shell() > 0.01F) {
            geo.tint(Math.round(frame.shell() * 255) << 24 | tint & 0xFFFFFF);
            geo.renderShell(pose, graphics.bufferSource(), packedLight, partialTick);
            graphics.flush();
        }
        geo.projectLocators(arrival.lens);
        RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }

    /** A light direction on its way from the world's sun on the block to the screen's, in this frame's normal space. */
    private Vector3f light(Vector3f world, Vector3f screen, float toScreen) {
        Vector3f out = arrival.light(world, blockTurn, new Vector3f());
        return out.lerp(screen, toScreen).normalize();
    }

    /** The block's packed world light moved towards full light; the light map is filtered, so a fraction of a level shows. */
    private static int towardsFullLight(int packed, float k) {
        int block = packed & 0xFFFF;
        int sky = packed >>> 16 & 0xFFFF;
        block = Math.round(block + (240 - block) * k);
        sky = Math.round(sky + (240 - sky) * k);
        return block | sky << 16;
    }

    /** The model's colour this frame: dim and cold before an ignition, fire-coloured as it catches, white when settled. */
    private static int tint(EntryTimeline.Frame frame, boolean burning) {
        float warmth = burning ? frame.warmth() : 0;
        float g = 1 - 0.3F * warmth;
        float b = 1 - 0.5F * warmth;
        return 0xFF000000 | 0xFF << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value) {
        return Math.round(Math.max(0, Math.min(1, value)) * 255);
    }

    /** The ignition's heat bloom over the firebox and its sparks, added on top of the kiln. */
    private void heat(GuiGraphics graphics, CutawayModel geo) {
        Vector3f fire = geo.locator("loc_fire");
        Vector3f fuel = geo.locator("loc_fuel");
        if (fire == null || fuel == null || !state().burning()) {
            return;
        }
        if (frame.glow() > 0.01F) {
            ensureGlow();
            float size = drawScale * 3.2F;
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 330);
            graphics.setColor(1, 0.55F, 0.2F, Math.min(1, frame.glow()));
            graphics.blit(GLOW, Math.round(fire.x - size / 2), Math.round(fire.y - size / 2), Math.round(size), Math.round(size), 0, 0, GLOW_SIZE,
                    GLOW_SIZE, GLOW_SIZE, GLOW_SIZE);
            graphics.setColor(1, 1, 1, 1);
            graphics.pose().popPose();
            RenderSystem.defaultBlendFunc();
        }
        if (frame.sparkAge() >= 0) {
            float perPx = drawScale / 16;
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 340);
            for (int i = 0; i < EntryTimeline.SPARKS; i++) {
                EntryTimeline.spark(i, frame.sparkAge(), spark);
                if (spark[2] <= 0) {
                    continue;
                }
                float x = fuel.x + spark[0] * perPx;
                float y = fuel.y - spark[1] * perPx;
                int core = fade(i % 3 == 0 ? ArfTokens.PLUM_50 : ArfTokens.TIER_5, spark[2]);
                int tail = fade(ArfTokens.BRAND_ORANGE, spark[2] * 0.7F);
                EntryTimeline.spark(i, Math.max(0, frame.sparkAge() - 0.03F), spark);
                ArfKit.stroke(graphics, tail, fuel.x + spark[0] * perPx, fuel.y - spark[1] * perPx, x, y, 1);
                graphics.fill(Math.round(x) - 1, Math.round(y) - 1, Math.round(x) + 1, Math.round(y) + 1, core);
            }
            graphics.pose().popPose();
        }
    }

    /** A soft round light, made once: white with an alpha that falls off with the square of the distance. */
    private static void ensureGlow() {
        if (glowReady) {
            return;
        }
        NativeImage image = new NativeImage(GLOW_SIZE, GLOW_SIZE, false);
        float half = GLOW_SIZE / 2F;
        for (int y = 0; y < GLOW_SIZE; y++) {
            for (int x = 0; x < GLOW_SIZE; x++) {
                float d = Math.min(1, (float) Math.hypot(x + 0.5F - half, y + 0.5F - half) / half);
                int alpha = Math.round((1 - d) * (1 - d) * 255);
                image.setPixelRGBA(x, y, alpha << 24 | 0xFFFFFF);
            }
        }
        net.minecraft.client.Minecraft.getInstance().getTextureManager().register(GLOW, new DynamicTexture(image));
        glowReady = true;
    }

    /** Watches the charge and output counts: ore taken into the dish and a new ingot each start a short move on the model. */
    private void watchFlow(SmelterState state) {
        long now = Util.getMillis();
        batch.sample(now, state.progress(), state.running());
        int charge = 0;
        ItemStack chargeItem = ItemStack.EMPTY;
        for (int i = 0; i < menu.layout().inputs(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            charge += stack.getCount();
            if (chargeItem.isEmpty() && !stack.isEmpty()) {
                chargeItem = stack;
            }
        }
        int output = 0;
        ItemStack outputItem = ItemStack.EMPTY;
        for (int i = 0; i < menu.layout().outputs(); i++) {
            ItemStack stack = menu.getSlot(menu.layout().inputs() + i).getItem();
            output += stack.getCount();
            if (outputItem.isEmpty() && !stack.isEmpty()) {
                outputItem = stack;
            }
        }
        boolean moves = MachineMotion.level() == ClientConfig.MachineMotion.FULL && frame.settled();
        // a hand that just took ore holds it or shift-clicked it; only the kiln drawing from the charge drops one
        boolean byHand = !menu.getCarried().isEmpty() || hasShiftDown();
        if (moves && state.running() && !byHand && chargeSeen > charge && !chargeItem.isEmpty()) {
            dropAt = now;
            dropping = chargeItem.copyWithCount(1);
        }
        if (moves && outputSeen >= 0 && output > outputSeen && !outputItem.isEmpty()) {
            castAt = now;
            casting = outputItem.copyWithCount(1);
        }
        chargeSeen = charge;
        outputSeen = output;
    }

    /** The ore falling from the hopper into the dish, and the cast ingot sliding from the mould to the output. */
    private void flow(GuiGraphics graphics, CutawayModel geo) {
        long now = Util.getMillis();
        float drop = (now - dropAt) / (float) FLOW_MS;
        if (drop < 1 && !dropping.isEmpty()) {
            itemAt(graphics, lerp(geo.locator("loc_input"), geo.locator(MELT[0]), drop * drop), dropping, 0.3F);
        }
        float cast = (now - castAt) / (float) FLOW_MS;
        if (cast < 1 && !casting.isEmpty()) {
            itemAt(graphics, lerp(geo.locator("loc_mould"), geo.locator("loc_output"), EntryTimeline.outCubic(cast)), casting, 0.34F);
        }
    }

    @Nullable
    private static Vector3f lerp(@Nullable Vector3f from, @Nullable Vector3f to, float k) {
        return from == null || to == null ? null : new Vector3f(from).lerp(to, k);
    }

    /** GUI px per block: the open kiln with its tap and mould is about 3.4 blocks wide and 3.6 high in this view. */
    private float kilnScale() {
        return Math.min(viewW / 3.6F, viewH / 3.7F);
    }

    private void itemAt(GuiGraphics graphics, @Nullable Vector3f point, ItemStack stack, float size) {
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
        boolean chromeFades = frame.chrome() < 1;
        if (chromeFades) {
            graphics.setColor(1, 1, 1, frame.chrome());
        }
        ArfKit.containerTitle(graphics, title, PAD, 5, panelW - 2 * PAD);
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX,
                inventoryLabelY, 9 * ArfKit.SLOT);
        if (chromeFades) {
            graphics.setColor(1, 1, 1, 1);
        }
        if (frame.labels() > 0.02F) {
            parts(graphics, state);
        }
        if (view == 0 && frame.leaders() > 0.02F) {
            leaders(graphics, state, state.fault(), mouseX - leftPos, mouseY - topPos);
        }
        graphics.pose().popPose();
    }

    /** The sentence, the time left, the part captions and the bath read-out, faded in by the arrival. */
    private void parts(GuiGraphics graphics, SmelterState state) {
        float alpha = frame.labels();
        Component sentence = sentence(state);
        int mood = switch (state.mood()) {
            case RUNNING -> ArfTokens.TEXT;
            case BLOCKED -> ArfTokens.STATE_DANGER;
            case WAITING -> ArfTokens.PLUM_500;
        };
        ArfKit.polygon(graphics, fade(mood, alpha), PAD + 3, 18, PAD + 6, 21, PAD + 3, 24, PAD, 21);
        float sentenceEnd = PAD + 10 + ArfKit.text(graphics, sentence, ArfKit.Font.BODY, ArfKit.BODY, PAD + 10, 16, fade(ArfTokens.TEXT, alpha), TutorialPaint.Align.LEFT);
        Component eta = eta(state);
        if (eta != null && sentenceEnd + 12 + ArfKit.width(eta, ArfKit.Font.LABEL, ArfKit.CAPTION) <= panelW - PAD) {
            ArfKit.text(graphics, eta, ArfKit.Font.LABEL, ArfKit.CAPTION, panelW - PAD, 17, fade(ArfTokens.TEXT_MUTED, alpha), TutorialPaint.Align.RIGHT);
        }

        SmelterState.Part fault = state.fault();
        float left = 0;
        float right = 0;
        caption(graphics, PAD + left, HEADER + 4, "gui.arffornia.smelter.part.charge", fault == SmelterState.Part.CHARGE, alpha);
        caption(graphics, rightColumn() + right, HEADER + 48, "gui.arffornia.smelter.part.output", fault == SmelterState.Part.OUTPUT, alpha);
        if (menu.hasFuel()) {
            caption(graphics, PAD + left, HEADER + 48, "gui.arffornia.smelter.part.firebox", fault == SmelterState.Part.FIREBOX, alpha);
            ArfKit.text(graphics, Component.translatable(state.fireKey()), ArfKit.Font.LABEL, ArfKit.CAPTION,
                    PAD + left + COLUMN / 2F, HEADER + 82, fade(ArfTokens.TEXT_MUTED, alpha), TutorialPaint.Align.CENTER);
        }
        // the bath sits above the output, as in the kiln: the leaders to the dish and to the tap then never cross
        caption(graphics, rightColumn() + right, HEADER + 4, "gui.arffornia.smelter.part.bath", false, alpha);
        float level = state.bathLevel() * frame.bath();
        Component bath = level <= 0.02F ? Component.translatable("gui.arffornia.smelter.bath.empty")
                : state.frozen() ? Component.translatable("gui.arffornia.smelter.bath.frozen", Math.round(level * 100))
                : Component.translatable("gui.arffornia.smelter.bath.level", Math.round(level * 100));
        int bx = Math.round(rightColumn() + right);
        ArfKit.text(graphics, bath, ArfKit.Font.BODY, ArfKit.BODY, bx + COLUMN / 2F, HEADER + 18, fade(ArfTokens.TEXT, alpha), TutorialPaint.Align.CENTER);
        if (alpha >= 1) {
            ArfKit.progress(graphics, bx + 6, HEADER + 32, COLUMN - 12, 4, level);
            if (state.frozen() && level > 0) {
                // set metal: the same bar, its molten orange turned grey
                float fill = Math.max(4, (COLUMN - 14) * level);
                graphics.fill(bx + 7, HEADER + 33, bx + 7 + Math.round(fill), HEADER + 35, ArfTokens.TEXT_MUTED);
            }
        }
    }

    /** "About 12 s" while the batch runs and its pace is known. */
    @Nullable
    private Component eta(SmelterState state) {
        int seconds = batch.secondsLeft();
        if (!state.running() || seconds < 0) {
            return null;
        }
        return seconds >= 120 ? Component.translatable("gui.arffornia.smelter.eta.minutes", Math.round(seconds / 60F))
                : Component.translatable("gui.arffornia.smelter.eta.seconds", Math.max(1, seconds));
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

    private void caption(GuiGraphics graphics, float x, int y, String key, boolean fault, float alpha) {
        ArfKit.text(graphics, Component.translatable(key), ArfKit.Font.LABEL, ArfKit.CAPTION, x + COLUMN / 2F, y,
                fade(fault ? FAULT_TEXT : ArfTokens.TEXT_MUTED, alpha), TutorialPaint.Align.CENTER);
    }

    /**
     * A thin line from a column label to its part in the kiln: always for the part that stops the machine (with a red
     * marker), otherwise only for the label or slot under the mouse, so the lines never cross over the cut.
     */
    private void leaders(GuiGraphics graphics, SmelterState state, SmelterState.Part fault, int mouseX, int mouseY) {
        CutawayModel geo = model();
        int left = viewX() + 1;
        int right = viewX() + viewW - 1;
        boolean leftColumn = mouseX >= 0 && mouseX < viewX();
        boolean rightColumn = mouseX >= rightColumn() - PAD && mouseX < panelW;
        boolean upper = mouseY >= HEADER && mouseY < HEADER + 44;
        boolean lower = mouseY >= HEADER + 44 && mouseY < HEADER + 92;
        if (fault == SmelterState.Part.CHARGE || leftColumn && upper) {
            leader(graphics, geo, "loc_melt_1", PAD + COLUMN, left, HEADER + 9, fault == SmelterState.Part.CHARGE);
        }
        if (menu.hasFuel() && (fault == SmelterState.Part.FIREBOX || leftColumn && lower)) {
            leader(graphics, geo, "loc_fuel", PAD + COLUMN, left, HEADER + 53, fault == SmelterState.Part.FIREBOX);
        }
        if (fault == SmelterState.Part.OUTPUT || rightColumn && lower) {
            leader(graphics, geo, "loc_output", rightColumn(), right, HEADER + 53, fault == SmelterState.Part.OUTPUT);
        }
        if (state.bathLevel() > 0.02F && rightColumn && upper) {
            leader(graphics, geo, "loc_melt_3", rightColumn(), right, HEADER + 9, false);
        }
    }

    /** A tick from the caption to the viewport's edge, then a straight line to the part, drawn on by the arrival. */
    private void leader(GuiGraphics graphics, CutawayModel geo, String locator, float captionX, float edgeX, float fromY, boolean fault) {
        Vector3f at = geo.locator(locator);
        if (at == null) {
            return;
        }
        float tx = Math.max(viewX() + 2, Math.min(viewX() + viewW - 2, at.x - leftPos));
        float ty = Math.max(HEADER + 2, Math.min(HEADER + viewH - 2, at.y - topPos));
        float drawn = frame.leaders();
        int colour = fade(fault ? ArfTokens.STATE_DANGER : 0xB0ECE6F5, drawn);
        ArfKit.stroke(graphics, colour, captionX, fromY, edgeX, fromY, 1);
        float ex = edgeX + (tx - edgeX) * drawn;
        float ey = fromY + (ty - fromY) * drawn;
        ArfKit.stroke(graphics, colour, edgeX, fromY, ex, ey, 1);
        if (drawn < 1) {
            return;
        }
        float r = fault ? 4 : 2;
        ArfKit.polygon(graphics, colour, tx, ty - r, tx + r, ty, tx, ty + r, tx - r, ty);
        if (fault) {
            ArfKit.polygon(graphics, ArfTokens.PLUM_50, tx, ty - 1.5F, tx + 1.5F, ty, tx, ty + 1.5F, tx - 1.5F, ty);
        }
    }

    /** Tooltips on the parts that are not slots: the bath and its time left, the fire, and what an empty slot takes. */
    private void partTooltip(GuiGraphics graphics, SmelterState state, int mouseX, int mouseY) {
        if (!frame.settled() || view != 0 || !menu.getCarried().isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        if (isHovering(rightColumn(), HEADER + 2, COLUMN, 36, mouseX, mouseY)) {
            lines.add(Component.translatable("gui.arffornia.smelter.tip.bath", Math.round(state.bathLevel() * 100)));
            Component eta = eta(state);
            if (eta != null) {
                lines.add(Component.translatable("gui.arffornia.smelter.tip.eta", eta).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        } else if (menu.hasFuel() && isHovering(PAD, HEADER + 78, COLUMN, 12, mouseX, mouseY)) {
            lines.add(state.burning() ? Component.translatable("gui.arffornia.smelter.tip.fire", Math.round(Math.min(1, state.burn() / 1000F) * 100))
                    : Component.translatable("gui.arffornia.smelter.tip.fire_out"));
        } else if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            int index = menu.slots.indexOf(hoveredSlot);
            if (index < menu.layout().inputs()) {
                lines.add(Component.translatable("gui.arffornia.smelter.tip.charge"));
            } else if (menu.hasFuel() && index == menu.layout().size()) {
                lines.add(Component.translatable("gui.arffornia.machine.fuel"));
            }
        }
        if (!lines.isEmpty()) {
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** The bath read-out, where the recipe viewer shows the Smelter's recipes on a click; relative to the panel. */
    public Rect2i recipeArea() {
        return new Rect2i(rightColumn(), HEADER + 2, COLUMN, 36);
    }

    private static int fade(int argb, float alpha) {
        int a = Math.round((argb >>> 24) * Math.max(0, Math.min(1, alpha)));
        // vanilla text treats an alpha under 4 as opaque
        return Math.max(4, a) << 24 | argb & 0xFFFFFF;
    }

    @Override
    public void removed() {
        super.removed();
        lifted = null;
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
