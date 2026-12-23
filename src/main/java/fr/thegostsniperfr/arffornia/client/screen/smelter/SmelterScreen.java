package fr.thegostsniperfr.arffornia.client.screen.smelter;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfIcons;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.lint.GuiLint;
import fr.thegostsniperfr.arffornia.client.mixin.SlotPositionAccessor;
import fr.thegostsniperfr.arffornia.client.screen.MachineHints;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterLayout.Rect;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.machine.MachineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.machine.RedstoneMode;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * The Smelter's screen, built around the kiln itself, opened in a cut ({@link SmelterLayout}): a header with the name,
 * a state chip; the ore, hearth and redstone cards on the left; the 3D view with the bath strip
 * under it; the output, tar and current-smelt cards on the right; the inventory in a drawer below. The real stacks sit
 * where they are in the kiln (the ore in the dish, the fuel on the coal bed, the ingots by the mould), a card under the
 * mouse draws a line to its part, and the part that stops the machine gets a red card and a red line. Fire, bath level
 * and crust follow the menu's synced numbers.
 * <p>
 * Each open plays the arrival ({@link EntryTimeline}): the model starts exactly where the player saw the block in the
 * world and the camera eases to the screen's framing ({@link ArrivalCamera}) while the kiln flares up; any key, click
 * or scroll skips it. While it runs, the charge dropped into the dish and each ingot cast are shown moving on the
 * model, and the time left on the batch is shown once measured.
 */
public class SmelterScreen extends AbstractContainerScreen<MachineMenu> {
    private static final String MODEL = "smelter";
    private static final float PITCH = 24;
    private static final float YAW = -24;
    private static final float WORK_LOOP = 8;
    private static final int FLOW_MS = 450;
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter_screen_glow");
    private static final int GLOW_SIZE = 64;
    /** JEI opens the recipes from the button or the bath strip; the pack ships it, but the mod does not require it. */
    private static final boolean RECIPE_VIEWER = ModList.get().isLoaded("jei");
    private static final int TOP_CLEARANCE = 34;
    private static final int SIDEBAR_CLEARANCE = 72;
    private static final ItemStack GHOST_FUEL = new ItemStack(Items.COAL);
    private static final ItemStack[] REDSTONE_ICONS = {new ItemStack(Items.GUNPOWDER), new ItemStack(Items.REDSTONE), new ItemStack(Items.REDSTONE_TORCH)};
    private static final int GRID_LINE = 0x0BB9A9B6;
    private static final int LEADER = 0xFFB3A7C2;
    private static final String[] MELT = {"loc_melt_1", "loc_melt_2", "loc_melt_3"};
    /** The model point the view centres: the kiln's middle, 1.3 blocks over its floor centre. */
    private static final Vector3f PIVOT = new Vector3f(0, 1.3F, 0);
    private static final Vector3f WORLD_LIGHT_0 = new Vector3f(0.2F, 1.0F, -0.7F).normalize();
    private static final Vector3f WORLD_LIGHT_1 = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();
    private static final Vector3f INVENTORY_LIGHT_0 = new Vector3f(0.2F, -1.0F, 1.0F).normalize();
    private static final Vector3f INVENTORY_LIGHT_1 = new Vector3f(-0.2F, -1.0F, 0.0F).normalize();

    /** Set by the scene harness to shoot the arrival at a fixed time since the open; null in play. */
    @Nullable
    public static Float forcedOpenMillis;

    private static CutawayModel model;
    private static boolean glowReady;

    private SmelterLayout L = SmelterLayout.roomy(false);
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
    private final MachineHints hints;
    private long lastFrameNanos;
    private float pitch = PITCH;
    private float yaw = YAW;
    private boolean turning;
    private float workClock = 1;

    public SmelterScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        hints = new MachineHints(menu);
    }

    private static CutawayModel model() {
        if (model == null) {
            model = new CutawayModel(MODEL);
        }
        return model;
    }

    /** Loads the kiln, its texture and the light ahead of the first open, which would otherwise stall while they load. */
    public static void warmUp() {
        ensureGlow();
        CutawayModel kiln = model();
        kiln.loadTexture();
        try (ByteBufferBuilder discarded = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE)) {
            kiln.render(new PoseStack(), MultiBufferSource.immediate(discarded), LightTexture.FULL_BRIGHT, 0);
        }
    }

    @Override
    protected void init() {
        L = SmelterLayout.fit(width, height, menu.hasTank());
        imageWidth = L.width();
        imageHeight = L.height();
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
        openedAt = Util.getMillis();
        skipped = false;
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
                leftPos + L.view().x() + L.view().w() / 2F, topPos + L.view().y() + L.view().h() * 0.5F);
    }

    /** The screen's turn of the model: seen from the front right, from above. */
    private static Quaternionf guiTurn() {
        return new Quaternionf().rotationX((float) Math.toRadians(PITCH)).rotateY((float) Math.toRadians(YAW));
    }

    // ------------------------------------------------------------------ slots

    /** Where the first slot frame of a card goes: under its label row, if it has one. */
    private int slotsX(Rect card) {
        return card.x() + (L.compact() ? 4 : 6);
    }

    private int slotsY(Rect card, int roomy, int compact) {
        return card.y() + (L.compact() ? compact + L.labelRow() : roomy);
    }

    /** Charge in the ore card, fuel in the hearth card, output in the output card, the inventory in the drawer. */
    private void placeSlots() {
        var layout = menu.layout();
        for (int i = 0; i < layout.inputs(); i++) {
            move(menu.getSlot(i), slotsX(L.ore()) + (i % 3) * SmelterLayout.SLOT, slotsY(L.ore(), 22, 4) + (i / 3) * SmelterLayout.SLOT);
        }
        for (int i = 0; i < layout.outputs(); i++) {
            move(menu.getSlot(layout.inputs() + i), slotsX(L.output()) + (i % 2) * SmelterLayout.SLOT,
                    slotsY(L.output(), 22, 4) + (i / 2) * SmelterLayout.SLOT);
        }
        int machineSlots = layout.size() + (menu.hasFuel() ? 1 : 0);
        if (menu.hasFuel()) {
            move(menu.getSlot(layout.size()), slotsX(L.hearth()), slotsY(L.hearth(), 20, 4));
        }
        for (int i = 0; i < 36; i++) {
            int row = i / 9;
            move(menu.getSlot(machineSlots + i), L.inventoryX() + (i % 9) * SmelterLayout.SLOT,
                    row < 3 ? L.inventoryY() + row * SmelterLayout.SLOT : L.hotbarY());
        }
    }

    /** A slot's item sits one pixel inside the frame at ({@code frameX}, {@code frameY}). */
    private static void move(Slot slot, int frameX, int frameY) {
        ((SlotPositionAccessor) slot).arffornia$setX(frameX + 1);
        ((SlotPositionAccessor) slot).arffornia$setY(frameY + 1);
    }

    private SmelterState state() {
        boolean chargeEmpty = true;
        for (int i = 0; i < menu.layout().inputs(); i++) {
            chargeEmpty &= menu.getSlot(i).getItem().isEmpty();
        }
        int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
        // a tar batch needs room in the tank, so any tar in it may be what blocks: the sentence then names both fixes
        boolean tarInTank = menu.hasTank() && capacity > 0 && menu.data().get(MachineData.FLUID_AMOUNT) > 0;
        SmelterState.Charge charge = chargeEmpty ? SmelterState.Charge.EMPTY : hints.recipe() == null ? SmelterState.Charge.REFUSED
                : hints.isComplete() ? SmelterState.Charge.COMPLETE : SmelterState.Charge.PARTIAL;
        boolean fuelLoaded = menu.hasFuel() && menu.getSlot(menu.layout().size()).hasItem();
        return new SmelterState(MachineData.status(menu.data()), menu.data().get(MachineData.PROGRESS), menu.data().get(MachineData.BURN), charge,
                menu.hasFuel(), fuelLoaded, tarInTank);
    }

    /** The share of the arrival played, 1 once it ended, was skipped or is not played. */
    private float entryProgress() {
        if (skipped || !arrives) {
            return 1;
        }
        float elapsed = forcedOpenMillis != null ? forcedOpenMillis : Util.getMillis() - openedAt;
        return Math.min(1, Math.max(0, elapsed / (EntryTimeline.SECONDS * 1000)));
    }

    // ------------------------------------------------------------------ controls

    /** A redstone mode button in the redstone card, in panel coordinates. */
    private Rect redstoneButton(int index) {
        Rect card = L.redstone();
        if (L.compact()) {
            return new Rect(card.x() + 4 + index * 18, card.y() + 4 + L.labelRow(), 18, 18);
        }
        return new Rect(card.x() + 6 + index * 27, card.y() + 20, 22, 18);
    }

    /** The "Recipes" button at the strip's right end, or null without JEI or when the strip is too narrow for it. */
    @Nullable
    private Rect recipesButton() {
        if (!RECIPE_VIEWER) {
            return null;
        }
        Rect strip = L.strip();
        int w = ArfKit.snap(ArfKit.width(Component.translatable("gui.arffornia.smelter.recipes"), ArfKit.Font.UI, ArfKit.BODY) + 14);
        if (strip.w() < 180 + w) {
            return null;
        }
        return new Rect(strip.right() - 6 - w, strip.y() + (strip.h() - L.recipesHeight()) / 2, w, L.recipesHeight());
    }

    private boolean over(Rect rect, double mouseX, double mouseY) {
        return rect.contains(mouseX - leftPos, mouseY - topPos);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!skipped && !frame.settled()) {
            // the slots are not where they will be yet: this click only skips the arrival
            skipped = true;
            return true;
        }
        skipped = true;
        RedstoneMode current = MachineData.redstone(menu.data());
        for (RedstoneMode mode : RedstoneMode.values()) {
            if (over(redstoneButton(mode.ordinal()), mouseX, mouseY)) {
                if (mode != current) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MachineMenu.SET_REDSTONE + mode.ordinal());
                }
                click();
                return true;
            }
        }
        if (button == 0 && over(L.view(), mouseX, mouseY) && menu.getCarried().isEmpty()) {
            turning = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Dragging in the view turns the kiln, from level with it to well above. */
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!turning) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        yaw += (float) dragX;
        pitch = Math.clamp(pitch + (float) dragY, 0, 70);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (turning && button == 0) {
            turning = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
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
        hints.update();
        SmelterState state = state();
        if (state.running() && MachineMotion.level() != ClientConfig.MachineMotion.STATIC) {
            workClock = (workClock + seconds) % WORK_LOOP;
        }
        entryT = entryProgress();
        frame = arrives ? EntryTimeline.at(entryT) : EntryTimeline.SETTLED;
        watchFlow(state);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        partTooltip(graphics, state, mouseX, mouseY);
    }

    /** The world behind darkens with the arrival, as far as vanilla's container backdrop at its end. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (frame.dim() > 0.01F) {
            graphics.fillGradient(0, 0, width, height, fade(0xC0101010, frame.dim()), fade(0xD0101010, frame.dim()));
        }
        renderBg(graphics, partialTick, mouseX, mouseY);
    }

    // ------------------------------------------------------------------ the panel

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        SmelterState state = state();
        boolean chromeFades = frame.chrome() < 1;
        if (chromeFades) {
            graphics.setColor(1, 1, 1, frame.chrome());
        }
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        frame(graphics);
        SmelterState.Part fault = state.fault();
        card(graphics, L.ore(), fault == SmelterState.Part.CHARGE, false);
        card(graphics, L.hearth(), fault == SmelterState.Part.FIREBOX, false);
        card(graphics, L.redstone(), false, false);
        card(graphics, L.output(), fault == SmelterState.Part.OUTPUT, false);
        if (L.tar() != null) {
            card(graphics, L.tar(), false, false);
        }
        card(graphics, L.smelt(), false, false);
        boolean stripHover = RECIPE_VIEWER && frame.settled() && over(L.strip(), mouseX, mouseY);
        ArfKit.framed(graphics, L.strip().x(), L.strip().y(), L.strip().w(), L.strip().h(), 0, 0, 3, 3, stripHover ? ArfTokens.PLUM_300 : ArfTokens.BORDER,
                stripHover ? ArfTokens.SURFACE : ArfTokens.PLUM_900);
        Rect recipes = recipesButton();
        // the strip opens the recipes itself only when it has no button for it
        GuiLint.box(graphics, "card", L.strip().x(), L.strip().y(), L.strip().w(), L.strip().h(), ArfTokens.BORDER, ArfTokens.SURFACE, "",
                RECIPE_VIEWER && recipes == null);
        if (recipes != null) {
            boolean hover = frame.settled() && over(recipes, mouseX, mouseY);
            ArfKit.framed(graphics, recipes.x(), recipes.y(), recipes.w(), recipes.h(), 2, 0, 2, 0, hover ? ArfTokens.PLUM_300 : ArfKit.CONTROL_BORDER,
                    hover ? ArfTokens.SURFACE_RAISED : ArfTokens.PLUM_900);
            GuiLint.box(graphics, "button", recipes.x(), recipes.y(), recipes.w(), recipes.h(), ArfKit.CONTROL_BORDER, ArfTokens.PLUM_900, "", true);
        }
        progressBar(graphics, hearthBar(), Math.min(1, state.burn() / 1000F), ArfTokens.ACCENT, ArfTokens.PLUM_700);
        bathBar(graphics, state);
        if (L.tar() != null) {
            int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
            float tar = capacity > 0 ? menu.data().get(MachineData.FLUID_AMOUNT) / (float) capacity : 0;
            progressBar(graphics, tarBar(), tar, ArfKit.TAR, ArfTokens.PLUM_700);
        }
        for (Slot slot : menu.slots) {
            slotFrame(graphics, slot.x - 1, slot.y - 1, ArfTokens.PLUM_700);
        }
        if (menu.hasFuel()) {
            // coal is near black: it needs a lighter bed than the other slots
            Slot fuel = menu.getSlot(menu.layout().size());
            graphics.fill(fuel.x, fuel.y, fuel.x + 16, fuel.y + 16, MachineHints.PLATE);
        }
        if (fault == SmelterState.Part.FIREBOX && menu.hasFuel()) {
            Slot fuel = menu.getSlot(menu.layout().size());
            slotFrame(graphics, fuel.x - 1, fuel.y - 1, ArfTokens.STATE_DANGER);
            graphics.fill(fuel.x, fuel.y, fuel.x + 16, fuel.y + 16, MachineHints.PLATE);
            Slot coal = firstFuelInInventory();
            if (coal != null) {
                slotFrame(graphics, coal.x - 1, coal.y - 1, ArfTokens.ACCENT);
            }
        }
        Rect viewRect = L.view();
        graphics.fill(viewRect.x(), viewRect.y(), viewRect.right(), viewRect.bottom(), ArfTokens.BORDER);
        graphics.fill(viewRect.x() + 1, viewRect.y() + 1, viewRect.right() - 1, viewRect.bottom() - 1, ArfTokens.PLUM_950);
        for (int x = viewRect.x() + 8; x < viewRect.right() - 1; x += 8) {
            graphics.fill(x, viewRect.y() + 1, x + 1, viewRect.bottom() - 1, GRID_LINE);
        }
        for (int y = viewRect.y() + 8; y < viewRect.bottom() - 1; y += 8) {
            graphics.fill(viewRect.x() + 1, y, viewRect.right() - 1, y + 1, GRID_LINE);
        }
        brackets(graphics, viewRect);
        GuiLint.box(graphics, "well", viewRect.x(), viewRect.y(), viewRect.w(), viewRect.h(), ArfTokens.BORDER, ArfTokens.SURFACE, "", false);
        graphics.pose().popPose();
        if (chromeFades) {
            graphics.setColor(1, 1, 1, 1);
        }
        if (frame.chrome() >= 0.6F) {
            controls(graphics, mouseX, mouseY);
            if (frame.settled()) {
                hints.drawMissing(graphics, leftPos, topPos);
                if (menu.hasFuel() && !menu.getSlot(menu.layout().size()).hasItem()) {
                    Slot fuel = menu.getSlot(menu.layout().size());
                    MachineHints.draw(graphics, GHOST_FUEL, leftPos + fuel.x, topPos + fuel.y);
                }
            }
        }
        renderKiln(graphics, partialTick, leftPos + viewRect.x(), topPos + viewRect.y());
    }

    /** The body and the inventory drawer under it, joined: one outline, the orange ticks on the two big corners. */
    private void frame(GuiGraphics graphics) {
        Rect drawer = L.drawer();
        int body = L.bodyHeight();
        int w = L.width();
        ArfKit.frame(graphics, drawer.x(), drawer.y(), drawer.w(), drawer.h(), 0, 0, 6, 6);
        ArfKit.frame(graphics, 0, 0, w, body, ArfKit.CORNER, 2, ArfKit.CORNER, 2);
        // open the seam: the body's bottom edge and shadow give way to the drawer's inside
        graphics.fill(drawer.x() + 2, body - 3, drawer.right() - 2, body + 2, ArfKit.PANEL_FILL);
        graphics.fill(drawer.x() + 1, body - 3, drawer.x() + 2, body + 2, ArfTokens.BORDER);
        graphics.fill(drawer.right() - 2, body - 3, drawer.right() - 1, body + 2, ArfTokens.BORDER);
        ArfKit.cornerTicks(graphics, 0, 0, w, body);
        int header = L.header();
        ArfKit.chamfer(graphics, 2, 2, w - 4, header - 2, 7, 1, 0, 0, ArfTokens.PLUM_900);
        graphics.fill(2, header, w - 2, header + 1, ArfTokens.BORDER);
        int titleW = Math.round(ArfKit.width(title, ArfKit.Font.DISPLAY, titleSize()));
        graphics.fill(L.title().x(), header, L.title().x() + titleW, header + 1, ArfTokens.ACCENT);
    }

    private float titleSize() {
        return L.compact() ? ArfKit.TITLE : ArfKit.DISPLAY;
    }

    /** A card: dark plate, quiet border, the top-left and bottom-right corners cut; red when its part stops the machine. */
    private static void card(GuiGraphics graphics, Rect rect, boolean fault, boolean hover) {
        int border = fault ? ArfTokens.STATE_DANGER : hover ? ArfTokens.PLUM_300 : ArfTokens.BORDER;
        ArfKit.framed(graphics, rect.x(), rect.y(), rect.w(), rect.h(), 3, 0, 3, 0, border, fault ? ArfKit.DANGER_PLATE : ArfTokens.PLUM_900);
        GuiLint.box(graphics, "card", rect.x(), rect.y(), rect.w(), rect.h(), ArfTokens.BORDER, ArfTokens.SURFACE, "", false);
    }

    /** An 18x18 slot frame closed on all four sides. */
    private static void slotFrame(GuiGraphics graphics, int x, int y, int ring) {
        graphics.fill(x, y, x + SmelterLayout.SLOT, y + SmelterLayout.SLOT, ring);
        graphics.fill(x + 1, y + 1, x + SmelterLayout.SLOT - 1, y + SmelterLayout.SLOT - 1, ArfKit.WELL);
    }

    /** The view's orange corner brackets. */
    private static void brackets(GuiGraphics graphics, Rect rect) {
        int x1 = rect.x();
        int y1 = rect.y();
        int x2 = rect.right();
        int y2 = rect.bottom();
        int c = ArfTokens.ACCENT;
        graphics.fill(x1, y1, x1 + 5, y1 + 1, c);
        graphics.fill(x1, y1, x1 + 1, y1 + 5, c);
        graphics.fill(x2 - 5, y1, x2, y1 + 1, c);
        graphics.fill(x2 - 1, y1, x2, y1 + 5, c);
        graphics.fill(x1, y2 - 1, x1 + 5, y2, c);
        graphics.fill(x1, y2 - 5, x1 + 1, y2, c);
        graphics.fill(x2 - 5, y2 - 1, x2, y2, c);
        graphics.fill(x2 - 1, y2 - 5, x2, y2, c);
    }

    /**
     * One bar style for the whole screen: a well with a 1 px edge and cut ends, the fill with a lit top line. The bath
     * bar's edge is a control's: the strip opens the recipes.
     */
    private static void progressBar(GuiGraphics graphics, @Nullable Rect bar, float fraction, int fill, int edge) {
        if (bar == null) {
            return;
        }
        float cut = Math.min(2, bar.h() / 2F);
        ArfKit.chamfer(graphics, bar.x(), bar.y(), bar.w(), bar.h(), cut, cut, cut, cut, edge);
        ArfKit.chamfer(graphics, bar.x() + 1, bar.y() + 1, bar.w() - 2, bar.h() - 2, cut - 1, cut - 1, cut - 1, cut - 1, ArfKit.WELL);
        float k = Math.max(0, Math.min(1, fraction));
        if (k > 0) {
            float fw = Math.max(2, (bar.w() - 2) * k);
            ArfKit.chamfer(graphics, bar.x() + 1, bar.y() + 1, fw, bar.h() - 2, cut - 1, cut - 1, cut - 1, cut - 1, fill);
            graphics.fill(bar.x() + 1, bar.y() + 1, Math.round(bar.x() + 1 + fw), bar.y() + 2, fill == ArfKit.TAR ? ArfKit.TAR_HI : ArfKit.GOLD);
        }
        GuiLint.box(graphics, "progress", bar.x(), bar.y(), bar.w(), bar.h(), edge, ArfTokens.SURFACE, "", false);
    }

    @Nullable
    private Rect hearthBar() {
        if (!menu.hasFuel()) {
            return null;
        }
        return L.fuelBar();
    }

    @Nullable
    private Rect tarBar() {
        Rect card = L.tar();
        if (card == null) {
            return null;
        }
        return L.compact() ? new Rect(card.x() + 4, card.y() + 7 + L.labelRow(), card.w() - 8, 8) : new Rect(card.x() + 6, card.y() + 24, card.w() - 12, 10);
    }

    /** The bath bar in the strip: a fixed width, so a set bath only changes the value's words. */
    /** The current smelt's item icons need a row of their own: a short compact card shows only the time left. */
    private boolean showsRecipeIcons() {
        return recipe() != null && (!L.compact() || L.smelt().h() >= 40 + L.labelRow() || eta(state()) == null);
    }

    private Rect bathBarRect() {
        Rect strip = L.strip();
        int labelEnd = strip.x() + 12 + ArfKit.snap(ArfKit.width(Component.translatable("gui.arffornia.smelter.part.bath"), ArfKit.Font.LABEL, ArfKit.CAPTION));
        // room for the widest value, a set full bath: the bar keeps one width whatever the value says
        int valueW = 8 + ArfKit.snap(ArfKit.width(Component.translatable("gui.arffornia.smelter.bath.frozen", 100), ArfKit.Font.STRONG,
                L.compact() ? ArfKit.CAPTION : ArfKit.BODY));
        Rect recipes = recipesButton();
        int end = (recipes != null ? recipes.x() - 6 : strip.right() - 6) - valueW;
        return new Rect(labelEnd, strip.y() + (strip.h() - 8) / 2, Math.max(12, end - labelEnd), 8);
    }

    private void bathBar(GuiGraphics graphics, SmelterState state) {
        Rect bar = bathBarRect();
        float level = state.bathLevel();
        progressBar(graphics, bar, level, state.frozen() ? ArfTokens.TEXT_MUTED : ArfTokens.ACCENT, ArfKit.CONTROL_BORDER);
    }

    /** The first stack in the player's inventory that burns: ringed when the fire is out, so the player sees what to move. */
    @Nullable
    private Slot firstFuelInInventory() {
        int first = menu.layout().size() + 1;
        for (int i = first; i < menu.slots.size(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty() && MachineBlockEntity.isFuel(stack)) {
                return menu.getSlot(i);
            }
        }
        return null;
    }

    /** The redstone buttons with their items, and the arrow of the current smelt. */
    private void controls(GuiGraphics graphics, int mouseX, int mouseY) {
        RedstoneMode current = MachineData.redstone(menu.data());
        for (RedstoneMode mode : RedstoneMode.values()) {
            Rect b = shift(redstoneButton(mode.ordinal()));
            boolean on = mode == current;
            boolean hover = frame.settled() && b.contains(mouseX, mouseY);
            ArfKit.framed(graphics, b.x(), b.y(), b.w(), b.h(), mode.ordinal() == 0 ? 2 : 0, 0, mode.ordinal() == 2 ? 2 : 0, 0,
                    on ? ArfTokens.ACCENT : hover ? ArfTokens.PLUM_300 : ArfKit.CONTROL_BORDER, on ? ArfTokens.SURFACE_RAISED : ArfTokens.PLUM_900);
            GuiLint.box(graphics, "button", b.x(), b.y(), b.w(), b.h(), on ? ArfTokens.ACCENT : ArfKit.CONTROL_BORDER, ArfTokens.PLUM_900, "", true);
            graphics.renderFakeItem(REDSTONE_ICONS[mode.ordinal()], b.x() + (b.w() - 16) / 2, b.y() + (b.h() - 16) / 2);
        }
        if (showsRecipeIcons()) {
            int[] at = smeltIcons();
            graphics.renderFakeItem(recipeInput(), leftPos + at[0], topPos + at[1]);
            ArfIcons.ARROW.draw(graphics, leftPos + at[0] + 21, topPos + at[1] + 4, 1);
            graphics.renderFakeItem(recipe().mainResult(), leftPos + at[0] + 30, topPos + at[1]);
        }
    }

    private Rect shift(Rect rect) {
        return new Rect(leftPos + rect.x(), topPos + rect.y(), rect.w(), rect.h());
    }

    /** Where the current smelt's input icon goes, in panel coordinates; the arrow and output follow it. */
    private int[] smeltIcons() {
        Rect card = L.smelt();
        return L.compact() ? new int[]{card.x() + 4, card.y() + 4 + L.labelRow()} : new int[]{card.x() + 6, card.y() + 22};
    }

    /** The recipe's first ingredient as it lies in the machine, whatever slot it is in. */
    private ItemStack recipeInput() {
        for (int i = 0; recipe() != null && i < menu.layout().inputs(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (recipe().ingredients().getFirst().ingredient().test(stack)) {
                return stack.copyWithCount(1);
            }
        }
        for (int i = 0; i < menu.layout().inputs(); i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                return stack.copyWithCount(1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** The recipe the charge makes; null until all of it is in. */
    @Nullable
    private MachineRecipe recipe() {
        return hints.isComplete() ? hints.recipe() : null;
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        if (frame.chrome() >= 0.6F) {
            super.renderSlot(graphics, slot);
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
        float level = state.bathLevel();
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
            ArfKit.scissor(graphics, vx + 1, vy + 1, vx + L.view().w() - 1, vy + L.view().h() - 1);
        }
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
        pose.translate(vx + L.view().w() / 2F, vy + L.view().h() * 0.5F, ArrivalCamera.DEPTH);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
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
        return Math.min(L.view().w() / 3.6F, L.view().h() / 3.7F);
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

    // ------------------------------------------------------------------ labels

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        SmelterState state = state();
        graphics.pose().pushPose();
        // above the kiln and its items (the model reaches about z 350), below vanilla tooltips (400)
        graphics.pose().translate(0, 0, 360);
        float alpha = frame.chrome();
        float labels = Math.min(alpha, frame.labels());
        ArfKit.centredText(graphics, title, ArfKit.Font.DISPLAY, titleSize(), L.title().x(), 2, L.header() - 2, fade(ArfTokens.TEXT, alpha),
                TutorialPaint.Align.LEFT);
        chip(graphics, state, labels);
        ArfKit.text(graphics, playerInventoryTitle, ArfKit.Font.LABEL, ArfKit.CAPTION, L.inventoryX(), L.inventoryLabelY(), fade(ArfTokens.TEXT_MUTED, alpha),
                TutorialPaint.Align.LEFT);
        if (labels > 0.02F) {
            cards(graphics, state, labels);
        }
        if (frame.leaders() > 0.02F) {
            leaders(graphics, state, mouseX - leftPos, mouseY - topPos);
        }
        graphics.pose().popPose();
    }

    /** The state chip right of the title: a diamond and a few words, red when the machine is stopped. */
    private void chip(GuiGraphics graphics, SmelterState state, float alpha) {
        Rect chip = chipRect(state);
        if (chip == null || alpha <= 0.02F) {
            return;
        }
        boolean blocked = state.mood() == SmelterState.Mood.BLOCKED;
        int dot = switch (state.mood()) {
            case RUNNING -> ArfTokens.SECOND_TEXT;
            case BLOCKED -> ArfTokens.STATE_DANGER;
            case WAITING -> ArfTokens.PLUM_300;
        };
        ArfKit.framed(graphics, chip.x(), chip.y(), chip.w(), chip.h(), 2, 0, 2, 0, fade(blocked ? ArfTokens.STATE_DANGER : ArfTokens.BORDER, alpha),
                fade(blocked ? ArfKit.DANGER_PLATE : ArfTokens.SURFACE, alpha));
        GuiLint.box(graphics, "badge", chip.x(), chip.y(), chip.w(), chip.h(), blocked ? ArfKit.DANGER_TEXT : ArfTokens.TEXT,
                blocked ? ArfKit.DANGER_PLATE : ArfTokens.SURFACE, "", false);
        float cx = chip.x() + 6 + 3;
        float cy = chip.y() + chip.h() / 2F;
        ArfKit.polygon(graphics, fade(dot, alpha), cx, cy - 3, cx + 3, cy, cx, cy + 3, cx - 3, cy);
        ArfKit.centredText(graphics, Component.translatable(state.chipKey()), ArfKit.Font.UI, ArfKit.CAPTION, chip.x() + 16, chip.y(), chip.h(),
                fade(blocked ? ArfKit.DANGER_TEXT : ArfTokens.TEXT, alpha), TutorialPaint.Align.LEFT);
    }

    /** The chip's box in panel coordinates, or null when it does not fit between the title and the panel's edge. */
    @Nullable
    private Rect chipRect(SmelterState state) {
        int textW = ArfKit.snap(ArfKit.width(Component.translatable(state.chipKey()), ArfKit.Font.UI, ArfKit.CAPTION));
        int x = L.title().x() + Math.round(ArfKit.width(title, ArfKit.Font.DISPLAY, titleSize())) + (L.compact() ? 8 : 12);
        int h = L.compact() ? 12 : 14;
        int w = textW + 22;
        int limit = L.width() - (L.compact() ? 6 : 8);
        if (x + w > limit) {
            return null;
        }
        return new Rect(x, (L.header() + 2 - h) / 2, w, h);
    }

    private void cards(GuiGraphics graphics, SmelterState state, float alpha) {
        SmelterState.Part fault = state.fault();
        if (labelled()) {
            cardLabel(graphics, L.ore(), "gui.arffornia.smelter.part.charge", fault == SmelterState.Part.CHARGE, alpha);
            cardLabel(graphics, L.output(), "gui.arffornia.smelter.part.output", fault == SmelterState.Part.OUTPUT, alpha);
            cardLabel(graphics, L.redstone(), "gui.arffornia.smelter.part.redstone", false, alpha);
        }
        if (!L.compact()) {
            Component mode = Component.translatable(MachineData.redstone(menu.data()).translationKey() + ".short");
            ArfKit.centredText(graphics, mode, ArfKit.Font.BODY, ArfKit.CAPTION, L.redstone().x() + 6, L.redstone().y() + 42, 16,
                    fade(ArfTokens.TEXT, alpha), TutorialPaint.Align.LEFT);
        }
        if (menu.hasFuel()) {
            Rect hearth = L.hearth();
            if (labelled()) {
                cardLabel(graphics, hearth, "gui.arffornia.smelter.part.firebox", fault == SmelterState.Part.FIREBOX, alpha);
            }
            // a fire that is out says nothing here: the chip and the current-smelt card say "Stopped", the red card shows where
            if (!L.compact() && state.burning()) {
                ArfKit.centredText(graphics, Component.translatable("gui.arffornia.smelter.fire.lit"), ArfKit.Font.LABEL, ArfKit.CAPTION, hearth.right() - 6,
                        hearth.y() + 2, 16, fade(ArfTokens.ACCENT_TEXT, alpha), TutorialPaint.Align.RIGHT);
            }
            int slotY = hearth.y() + (L.compact() ? 4 + L.labelRow() : 20);
            Component burn = percent(state.burn() / 1000F);
            float burnSize = L.compact() ? ArfKit.BODY : ArfKit.TITLE;
            ArfIcons flame = state.burning() ? ArfIcons.FLAME : ArfIcons.FLAME_OUT;
            int numberX = hearth.right() - 6 - ArfKit.snap(ArfKit.width(burn, ArfKit.Font.STRONG, burnSize));
            int flameX = hearth.x() + (L.compact() ? 25 : 28);
            // French puts a space before "%", so the number can reach the flame: the flame keeps 2 px from it, moving up to
            // the label row when the slot leaves no room beside the number, and goes only on a card with no label row
            if (flameX + flame.width() + 2 <= numberX) {
                flame.draw(graphics, flameX, slotY + (L.fuelBarBesideSlot() ? 1 : 5), alpha);
            } else if (L.compact() && labelled()) {
                flame.draw(graphics, hearth.right() - 6 - flame.width(), hearth.y() + 3 + (L.labelRow() - flame.height()) / 2, alpha);
            }
            ArfKit.centredText(graphics, burn, ArfKit.Font.STRONG, burnSize, hearth.right() - 6, slotY, L.fuelBarBesideSlot() ? 12 : 18, fade(ArfKit.GOLD, alpha),
                    TutorialPaint.Align.RIGHT);
        }
        Rect tar = L.tar();
        if (tar != null && labelled()) {
            cardLabel(graphics, tar, "gui.arffornia.smelter.part.tar", false, alpha);
        }
        if (tar != null && !L.compact()) {
            int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
            float share = capacity > 0 ? menu.data().get(MachineData.FLUID_AMOUNT) / (float) capacity : 0;
            ArfKit.centredText(graphics, percent(share), ArfKit.Font.STRONG, ArfKit.BODY, tar.right() - 6, tar.y() + 2, 16, fade(ArfKit.GOLD, alpha),
                    TutorialPaint.Align.RIGHT);
        }
        strip(graphics, state, alpha);
        if (!smelt(graphics, state, alpha) && !state.running()) {
            reasonBand(graphics, state, alpha);
        }
    }

    /** What the machine waits for, across the top of the view when the current-smelt card is too small to say it. */
    private void reasonBand(GuiGraphics graphics, SmelterState state, float alpha) {
        Rect view = L.view();
        boolean blocked = state.mood() == SmelterState.Mood.BLOCKED;
        List<FormattedText> lines = ArfKit.wrap(sentence(state), ArfKit.Font.BODY, ArfKit.CAPTION, view.w() - 14, 3);
        int plate = blocked ? ArfKit.DANGER_PLATE : ArfTokens.SURFACE;
        int text = blocked ? ArfKit.DANGER_TEXT : ArfTokens.TEXT;
        int height = lines.size() * 10 + 6;
        ArfKit.framed(graphics, view.x() + 2, view.y() + 2, view.w() - 4, height, 2, 2, 2, 2, fade(blocked ? ArfTokens.STATE_DANGER : ArfTokens.BORDER, alpha),
                fade(plate, alpha));
        GuiLint.box(graphics, "badge", view.x() + 2, view.y() + 2, view.w() - 4, height, text, plate, "", false);
        ArfKit.lines(graphics, lines, ArfKit.CAPTION, 10, view.x() + 7, view.y() + 5, fade(text, alpha));
    }

    private MutableComponent sentence(SmelterState state) {
        if (state.running()) {
            return Component.translatable(state.sentenceKey(), recipeInput().getHoverName());
        }
        return hints.missing().isEmpty() && state.charge() == SmelterState.Charge.EMPTY && state.status() == MachineStatus.IDLE
                ? Component.translatable("gui.arffornia.smelter.state.see_recipes") : Component.translatable(state.sentenceKey(), MachineNeeds.names(hints.missing()));
    }

    /** Every card names itself in its top row, except in a compact body too short for that row. */
    private boolean labelled() {
        return !L.compact() || L.labelRow() > 0;
    }

    private void cardLabel(GuiGraphics graphics, Rect card, String key, boolean fault, float alpha) {
        cardLabel(graphics, card, key, fade(fault ? ArfKit.DANGER_TEXT : ArfTokens.TEXT_MUTED, alpha));
    }

    private void cardLabel(GuiGraphics graphics, Rect card, String key, int color) {
        if (L.compact()) {
            ArfKit.centredText(graphics, Component.translatable(key), ArfKit.Font.LABEL, ArfKit.CAPTION, card.x() + 4, card.y() + 3, L.labelRow(), color,
                    TutorialPaint.Align.LEFT);
            return;
        }
        ArfKit.centredText(graphics, Component.translatable(key), ArfKit.Font.LABEL, ArfKit.CAPTION, card.x() + 6, card.y() + 2, 16, color,
                TutorialPaint.Align.LEFT);
    }

    /** "Bath", its bar (drawn with the panel) and its value: a set bath says so in the value, the bar keeps its width. */
    private void strip(GuiGraphics graphics, SmelterState state, float alpha) {
        Rect strip = L.strip();
        Rect bar = bathBarRect();
        ArfKit.centredText(graphics, Component.translatable("gui.arffornia.smelter.part.bath"), ArfKit.Font.LABEL, ArfKit.CAPTION, strip.x() + 6, strip.y(),
                strip.h(), fade(ArfTokens.TEXT_MUTED, alpha), TutorialPaint.Align.LEFT);
        ArfKit.centredText(graphics, bathValue(state), ArfKit.Font.STRONG, L.compact() ? ArfKit.CAPTION : ArfKit.BODY, bar.right() + 6, strip.y(), strip.h(),
                fade(state.frozen() ? ArfTokens.TEXT_MUTED : ArfKit.GOLD, alpha), TutorialPaint.Align.LEFT);
        Rect recipes = recipesButton();
        if (recipes != null) {
            ArfKit.centredText(graphics, Component.translatable("gui.arffornia.smelter.recipes"), ArfKit.Font.UI, ArfKit.BODY, recipes.x() + recipes.w() / 2F,
                    recipes.y(), recipes.h(), fade(ArfTokens.TEXT, alpha), TutorialPaint.Align.CENTER);
        }
    }

    private Component bathValue(SmelterState state) {
        float level = state.bathLevel();
        if (level <= 0.02F) {
            // the charge is heating up: the bath fills once it starts to melt
            return Component.translatable(state.running() ? "gui.arffornia.smelter.bath.heating" : "gui.arffornia.smelter.bath.empty");
        }
        return state.frozen() ? Component.translatable("gui.arffornia.smelter.bath.frozen", Math.round(level * 100))
                : Component.translatable("gui.arffornia.smelter.bath.level", Math.round(level * 100));
    }

    private static Component percent(float share) {
        return Component.translatable("gui.arffornia.smelter.bath.level", Math.round(Math.max(0, Math.min(1, share)) * 100));
    }

    /**
     * The current smelt: what goes in and what comes out (icons drawn with the controls), then the time left while it
     * runs or, stopped, the sentence that says why and what to do.
     *
     * @return false when the card has no room for that sentence
     */
    private boolean smelt(GuiGraphics graphics, SmelterState state, float alpha) {
        Rect card = L.smelt();
        boolean paused = !state.running();
        if (labelled()) {
            cardLabel(graphics, card, state.smeltKey(), fade(paused ? ArfTokens.TEXT_MUTED : ArfTokens.ACCENT_TEXT, alpha));
        }
        int pad = L.compact() ? 4 : 6;
        int width = card.w() - 2 * pad;
        float y = card.y() + (L.compact() ? 4 + L.labelRow() : 22);
        if (showsRecipeIcons()) {
            y += 20;
            if (!L.compact() && card.h() >= 100) {
                List<FormattedText> name = ArfKit.wrap(recipe().mainResult().getHoverName(), ArfKit.Font.BODY, ArfKit.CAPTION, width, 2);
                y += ArfKit.lines(graphics, name, ArfKit.CAPTION, 10, card.x() + pad, y, fade(ArfTokens.TEXT, alpha)) + 4;
            }
        }
        Component eta = eta(state);
        if (eta != null) {
            float textX = card.x() + pad + ArfIcons.CLOCK.width() + 4;
            if (ArfKit.width(eta, ArfKit.Font.STRONG, ArfKit.CAPTION) > card.right() - pad - textX) {
                eta = shortEta();
            }
            ArfIcons.CLOCK.draw(graphics, card.x() + pad, Math.round(y) + 1, alpha);
            ArfKit.text(graphics, eta, ArfKit.Font.STRONG, ArfKit.CAPTION, textX, y, fade(ArfKit.GOLD, alpha), TutorialPaint.Align.LEFT);
            return true;
        }
        if (L.compact() && !labelled()) {
            if (!showsRecipeIcons()) {
                List<FormattedText> heading = ArfKit.wrap(Component.translatable(state.smeltKey()), ArfKit.Font.LABEL, ArfKit.CAPTION, width, 2);
                if (heading.size() * 10 <= card.bottom() - 4 - y) {
                    ArfKit.lines(graphics, heading, ArfKit.CAPTION, 10, card.x() + pad, y, fade(ArfTokens.TEXT_MUTED, alpha));
                }
            }
            return false;
        }
        float room = card.bottom() - 6 - y;
        List<FormattedText> lines = ArfKit.wrap(sentence(state), ArfKit.Font.BODY, ArfKit.CAPTION, width, 99);
        if (lines.size() * 10 > room) {
            return false;
        }
        ArfKit.lines(graphics, lines, ArfKit.CAPTION, 10, card.x() + pad, y, fade(state.mood() == SmelterState.Mood.BLOCKED ? ArfKit.DANGER_TEXT
                : ArfTokens.TEXT_MUTED, alpha));
        return true;
    }

    /** "~12 s" while the batch runs and its pace is known. */
    @Nullable
    private Component eta(SmelterState state) {
        int seconds = batch.secondsLeft();
        if (!state.running() || seconds < 0) {
            return null;
        }
        return seconds >= 120 ? Component.translatable("gui.arffornia.smelter.eta.short_minutes", Math.round(seconds / 60F))
                : Component.translatable("gui.arffornia.smelter.eta.short_seconds", Math.max(1, seconds));
    }

    /** "~9 s": the time left without words, for a narrow card. */
    private Component shortEta() {
        int seconds = batch.secondsLeft();
        return seconds >= 120 ? Component.translatable("gui.arffornia.smelter.eta.tiny_minutes", Math.round(seconds / 60F))
                : Component.translatable("gui.arffornia.smelter.eta.tiny_seconds", Math.max(1, seconds));
    }

    /**
     * A thin line from a card to its part in the kiln: always for the part that stops the machine (with a red marker),
     * otherwise only for the card under the mouse, so the lines never cross over the cut.
     */
    private void leaders(GuiGraphics graphics, SmelterState state, int mouseX, int mouseY) {
        CutawayModel geo = model();
        SmelterState.Part fault = state.fault();
        Rect view = L.view();
        if (fault == SmelterState.Part.CHARGE || L.ore().contains(mouseX, mouseY)) {
            leader(graphics, geo, "loc_melt_1", L.ore().right(), view.x() + 1, L.ore().y() + 10, fault == SmelterState.Part.CHARGE);
        }
        if (menu.hasFuel() && (fault == SmelterState.Part.FIREBOX || L.hearth().contains(mouseX, mouseY))) {
            leader(graphics, geo, "loc_fuel", L.hearth().right(), view.x() + 1, L.hearth().y() + 10, fault == SmelterState.Part.FIREBOX);
        }
        if (fault == SmelterState.Part.OUTPUT || L.output().contains(mouseX, mouseY)) {
            leader(graphics, geo, "loc_output", L.output().x(), view.right() - 1, L.output().y() + 10, fault == SmelterState.Part.OUTPUT);
        }
        if (state.bathLevel() > 0.02F && L.strip().contains(mouseX, mouseY)) {
            Vector3f at = geo.locator("loc_melt_3");
            if (at != null) {
                float x = Math.max(view.x() + 2, Math.min(view.right() - 2, at.x - leftPos));
                leaderTo(graphics, at, x, L.strip().y(), x, view.bottom() - 1, false);
            }
        }
    }

    private void leader(GuiGraphics graphics, CutawayModel geo, String locator, float cardEdge, float viewEdge, float fromY, boolean fault) {
        Vector3f at = geo.locator(locator);
        if (at != null) {
            leaderTo(graphics, at, cardEdge, fromY, viewEdge, fromY, fault);
        }
    }

    /** A tick from the card to the view's edge, then a straight line to the part, drawn on by the arrival. */
    private void leaderTo(GuiGraphics graphics, Vector3f at, float fromX, float fromY, float edgeX, float edgeY, boolean fault) {
        Rect view = L.view();
        float tx = Math.max(view.x() + 2, Math.min(view.right() - 2, at.x - leftPos));
        float ty = Math.max(view.y() + 2, Math.min(view.bottom() - 2, at.y - topPos));
        float drawn = frame.leaders();
        int colour = fade(fault ? ArfTokens.STATE_DANGER : LEADER, drawn);
        ArfKit.stroke(graphics, colour, fromX, fromY, edgeX, edgeY, 1);
        ArfKit.stroke(graphics, colour, edgeX, edgeY, edgeX + (tx - edgeX) * drawn, edgeY + (ty - edgeY) * drawn, 1);
        if (drawn < 1) {
            return;
        }
        float r = fault ? 4 : 3;
        ArfKit.polygon(graphics, colour, tx, ty - r, tx + r, ty, tx, ty + r, tx - r, ty);
        ArfKit.polygon(graphics, fault ? ArfTokens.PLUM_50 : ArfTokens.PLUM_950, tx, ty - 1.5F, tx + 1.5F, ty, tx, ty + 1.5F, tx - 1.5F, ty);
    }

    /** Tooltips on what is not a slot: the chip, the cards, the bath strip, the buttons, and what an empty slot takes. */
    private void partTooltip(GuiGraphics graphics, SmelterState state, int mouseX, int mouseY) {
        if (!frame.settled() || !menu.getCarried().isEmpty()) {
            return;
        }
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        List<Component> lines = new ArrayList<>();
        Rect chip = chipRect(state);
        if (hoveredSlot != null) {
            if (!hoveredSlot.hasItem()) {
                int index = menu.slots.indexOf(hoveredSlot);
                if (index < menu.layout().inputs()) {
                    lines.add(hints.missing().isEmpty() ? Component.translatable("gui.arffornia.smelter.state.see_recipes")
                            : Component.translatable("gui.arffornia.smelter.state.waiting", MachineNeeds.names(hints.missing())));
                } else if (menu.hasFuel() && index == menu.layout().size()) {
                    lines.add(Component.translatable("gui.arffornia.machine.fuel"));
                }
            }
        } else if (chip != null && chip.contains(x, y)) {
            lines.add(sentence(state));
        } else if (L.strip().contains(x, y)) {
            lines.add(Component.translatable("gui.arffornia.smelter.tip.bath", Math.round(state.bathLevel() * 100)));
            if (state.frozen()) {
                lines.add(Component.translatable("gui.arffornia.smelter.tip.frozen").withStyle(ChatFormatting.GRAY));
            }
            Component eta = eta(state);
            if (eta != null) {
                lines.add(Component.translatable("gui.arffornia.smelter.tip.eta", eta).withStyle(ChatFormatting.GRAY));
            }
        } else if (menu.hasFuel() && L.hearth().contains(x, y)) {
            lines.add(Component.translatable("gui.arffornia.smelter.part.firebox"));
            lines.add((state.burning() ? Component.translatable("gui.arffornia.smelter.tip.fire", Math.round(Math.min(1, state.burn() / 1000F) * 100))
                    : Component.translatable("gui.arffornia.smelter.tip.fire_out")).withStyle(ChatFormatting.GRAY));
        } else if (L.tar() != null && L.tar().contains(x, y)) {
            lines.add(Component.translatable("gui.arffornia.smelter.part.tar"));
            lines.add(Component.translatable("gui.arffornia.smelter.value.tank", menu.data().get(MachineData.FLUID_AMOUNT),
                    menu.data().get(MachineData.FLUID_CAPACITY)).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("gui.arffornia.smelter.tip.tar").withStyle(ChatFormatting.GRAY));
        } else if (L.smelt().contains(x, y)) {
            lines.add(Component.translatable(state.smeltKey()));
            if (recipe() != null) {
                lines.add(Component.translatable("gui.arffornia.smelter.tip.makes", recipe().mainResult().getHoverName()).withStyle(ChatFormatting.GRAY));
            }
            lines.add(sentence(state).withStyle(ChatFormatting.GRAY));
        } else if (!labelled() && L.ore().contains(x, y)) {
            lines.add(Component.translatable("gui.arffornia.smelter.part.charge"));
        } else if (!labelled() && L.output().contains(x, y)) {
            lines.add(Component.translatable("gui.arffornia.smelter.part.output"));
        } else {
            for (RedstoneMode mode : RedstoneMode.values()) {
                if (redstoneButton(mode.ordinal()).contains(x, y)) {
                    lines.add(Component.translatable("gui.arffornia.machine.redstone", Component.translatable(mode.translationKey())));
                    lines.add(Component.translatable(mode.translationKey() + ".tip").withStyle(ChatFormatting.GRAY));
                }
            }
        }
        if (!lines.isEmpty()) {
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** Where the recipe viewer shows the Smelter's recipes on a click: the "Recipes" button, else the bath strip; relative to the panel. */
    /** The free corner under the body, right of the inventory drawer, in GUI px: on a small window the only room beside this screen. */
    public Rect2i freeCorner() {
        int x = leftPos + L.drawer().x() + L.drawer().w();
        int y = topPos + L.bodyHeight();
        return new Rect2i(x, y, width - x, height - y);
    }

    public Rect2i recipeArea() {
        Rect area = recipesButton() != null ? recipesButton() : L.strip();
        return new Rect2i(area.x(), area.y(), area.w(), area.h());
    }

    private static int fade(int argb, float alpha) {
        int a = Math.round((argb >>> 24) * Math.max(0, Math.min(1, alpha)));
        // vanilla text treats an alpha under 4 as opaque
        return Math.max(4, a) << 24 | argb & 0xFFFFFF;
    }

    @Override
    public void removed() {
        super.removed();
        lastFrameNanos = 0;
    }

    public static boolean isSmelter(MachineMenu menu) {
        return MachineTypes.SMELTER.id().equals(menu.machineId());
    }
}
