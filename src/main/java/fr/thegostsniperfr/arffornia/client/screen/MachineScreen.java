package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.KitContainerScreen;
import fr.thegostsniperfr.arffornia.client.gui.LiveLevel;
import fr.thegostsniperfr.arffornia.client.screen.smelter.MachineMotion;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.machine.MachineStatus;
import fr.thegostsniperfr.arffornia.machine.MachineTypes;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The screen every machine shares, drawn by the component kit so a new {@link fr.thegostsniperfr.arffornia.machine.SlotLayout}
 * needs no art: slots, an energy gauge, a progress bar and the machine status; for a firebox machine its fuel slot under
 * a flame, as in a furnace, and for a machine with a tank (spec 028) a fluid gauge on the right. A machine that can be
 * locked on a recipe has a button for it under its outputs, which opens a {@link RecipePicker} in place of the machine.
 */
public class MachineScreen extends KitContainerScreen<MachineMenu> {
    private static final int GAUGE_X = 10;
    private static final int GAUGE_Y = 17;
    private static final int GAUGE_WIDTH = 12;
    private static final int GAUGE_HEIGHT = 52;
    private static final int BAR_WIDTH = 24;
    private static final int BAR_HEIGHT = 8;
    private static final int TANK_X = 156;
    private static final int STATUS_RIGHT = 8;
    private static final int TOOLTIP_WIDTH = 200;
    private static final int LOCK_X = MachineMenu.OUTPUT_X + 4;
    private static final int LOCK_Y = MachineMenu.FUEL_Y - 1;
    private static final int BACK_Y = 3;
    private static final int BACK_H = 12;
    private static final int FLAME_SIZE = 14;
    private static final int FLAME_X = MachineMenu.FUEL_X + 1;
    private static final int FLAME_Y = MachineMenu.FUEL_Y - FLAME_SIZE - 2;
    private static final int[] FLAME_HALF_WIDTHS = {1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 5, 4};

    private final MachineHints hints;
    private final LiveLevel fire = new LiveLevel();
    /** Rows of the flame that burn; a fire that goes out fades from its last size. */
    private int flameRows;
    private final RecipePicker picker = new RecipePicker();
    private RecipeLockButton lockButton;
    private ArfButton backButton;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.hints = new MachineHints(menu);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        topPos = ArfKit.clearOfSidebar(leftPos, topPos, imageHeight, height);
        lockButton = addRenderableWidget(new RecipeLockButton(leftPos + LOCK_X, topPos + LOCK_Y, this::pressLock));
        Component back = Component.translatable("gui.arffornia.machine.recipe.back");
        int width = ArfKit.buttonWidth(back) - ArfKit.PAD;
        backButton = addRenderableWidget(new ArfButton(leftPos + imageWidth - titleLabelX - width, topPos + BACK_Y, width, BACK_H, back,
                ArfKit.Variant.GHOST, pressed -> showRecipes(false)));
        showLock();
    }

    /** Shows the recipes to lock the machine on, or the machine. */
    private void showRecipes(boolean isShown) {
        if (isShown) {
            picker.open(MachineRecipe.allOf(minecraft.level.getRecipeManager(), menu.machineId()));
        } else {
            picker.close();
        }
        showLock();
    }

    /** The recipes again and again up to {@code count}: the lint's client loads few mods, so it knows few recipes. */
    public void showRecipesForTests(int count) {
        List<RecipeHolder<MachineRecipe>> known = MachineRecipe.allOf(minecraft.level.getRecipeManager(), menu.machineId());
        picker.open(Stream.generate(() -> known).flatMap(List::stream).limit(count).toList());
        showLock();
    }

    private boolean isLocked() {
        return menu.data().get(MachineData.RECIPE) != 0;
    }

    private Optional<MachineRecipe> lockedRecipe() {
        return menu.lockedRecipe(minecraft.level.getRecipeManager()).map(RecipeHolder::value);
    }

    private void showLock() {
        lockButton.visible = menu.canLockRecipe() && !picker.isOpen();
        backButton.visible = picker.isOpen();
        lockButton.show(isLocked(), lockedRecipe().map(MachineRecipe::mainResult).orElse(ItemStack.EMPTY));
    }

    private void pressLock() {
        if (isLocked()) {
            lock(0);
        } else {
            showRecipes(true);
        }
    }

    private void lock(int choice) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, MachineMenu.SET_RECIPE + choice);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        showLock();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - leftPos, y = mouseY - topPos;
        if (picker.isOpen() && picker.rows().contains(x, y)) {
            int place = picker.rows().pressed(x, y) ? -1 : picker.at(x, y);
            if (place >= 0 && button == InputConstants.MOUSE_BUTTON_LEFT && picker.isUnlocked(place)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
                lock(1 + place);
                showRecipes(false);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return picker.isOpen() && picker.rows().dragged(mouseY - topPos) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        picker.rows().released();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double byX, double byY) {
        return picker.isOpen() && picker.rows().scrolled(mouseX - leftPos, mouseY - topPos, byY) || super.mouseScrolled(mouseX, mouseY, byX, byY);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (picker.isOpen() && key == InputConstants.KEY_ESCAPE) {
            showRecipes(false);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    /** Under the open recipes nothing of the machine is there to point at. */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return !(picker.isOpen() && y < inventoryLabelY) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        if (!picker.isOpen() || slot.container instanceof Inventory) {
            super.renderSlot(graphics, slot);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        int recipe = picker.isOpen() ? picker.at(mouseX - leftPos, mouseY - topPos) : -1;
        if (recipe >= 0) {
            graphics.renderTooltip(font, picker.tooltip(recipe), Optional.empty(), mouseX, mouseY);
        } else if (lockButton.visible && lockButton.isHovered()) {
            renderLockTooltip(graphics, mouseX, mouseY);
        } else if (showsEnergy() && isHovering(GAUGE_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.energy",
                    MachineData.energy(menu.data()), MachineData.capacity(menu.data())), mouseX, mouseY);
        } else if (menu.hasTank() && isHovering(TANK_X, GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            int amount = menu.data().get(MachineData.FLUID_AMOUNT);
            int capacity = menu.data().get(MachineData.FLUID_CAPACITY);
            Component tank = amount > 0 && fluid() != Fluids.EMPTY
                    ? Component.translatable("gui.arffornia.machine.tank", new FluidStack(fluid(), 1).getHoverName(), amount, capacity)
                    : Component.translatable("gui.arffornia.machine.tank_empty", capacity);
            if ((amount == 0 || lacksFluid()) && getsTar()) {
                renderTarTooltip(graphics, tank, mouseX, mouseY);
            } else {
                graphics.renderTooltip(font, tank, mouseX, mouseY);
            }
        } else if (lacksFluid() && getsTar() && isOverStatus(mouseX, mouseY)) {
            renderTarTooltip(graphics, MachineData.statusText(menu.data()), mouseX, mouseY);
        } else if (menu.hasFuel() && hoveredSlot == null
                && isHovering(MachineMenu.FUEL_X, FLAME_Y, 16, MachineMenu.FUEL_Y + 16 - FLAME_Y, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), mouseX, mouseY);
        } else if (menu.hasFuel() && hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.x == MachineMenu.FUEL_X
                && hoveredSlot.y == MachineMenu.FUEL_Y) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.fuel"), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.slots.indexOf(hoveredSlot) < menu.layout().inputs() && !hints.missing().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("gui.arffornia.machine.add", MachineNeeds.names(hints.missing())), mouseX, mouseY);
        }
    }

    private void renderLockTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (isLocked()) {
            lines.addAll(font.split(lockButton.getMessage(), TOOLTIP_WIDTH));
            addGray(lines, "gui.arffornia.machine.recipe.only.tip");
        } else {
            lines.addAll(font.split(hints.isComplete() ? Component.translatable("gui.arffornia.machine.recipe.auto.now", hints.recipe().mainResult().getHoverName())
                    : Component.translatable("gui.arffornia.machine.recipe.auto.title"), TOOLTIP_WIDTH));
            addGray(lines, "gui.arffornia.machine.recipe.auto.tip");
        }
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    private void addGray(List<FormattedCharSequence> lines, String key) {
        lines.addAll(font.split(Component.translatable(key).withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
    }

    /** Also with a little in the tank, when a batch takes more. */
    private boolean lacksFluid() {
        return MachineData.status(menu.data()) == MachineStatus.NO_FLUID;
    }

    /** Every recipe of the Assembler that takes a fluid takes wood tar; the machine names any other fluid it waits for. */
    private boolean getsTar() {
        Fluid missing = BuiltInRegistries.FLUID.byId(menu.data().get(MachineData.MISSING_FLUID));
        return menu.machineId().equals(MachineTypes.ASSEMBLER.id()) && (missing == Fluids.EMPTY || missing == ModFluids.WOOD_TAR.get());
    }

    private void renderTarTooltip(GuiGraphics graphics, Component what, int mouseX, int mouseY) {
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(what, TOOLTIP_WIDTH));
        lines.addAll(font.split(Component.translatable("gui.arffornia.assembler.get_tar").withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    private boolean isOverStatus(int mouseX, int mouseY) {
        int width = (int) Math.ceil(ArfKit.width(MachineData.statusText(menu.data()), ArfKit.Font.LABEL, ArfKit.CAPTION));
        return isHovering(imageWidth - STATUS_RIGHT - width, inventoryLabelY, width, font.lineHeight, mouseX, mouseY);
    }

    private static int gap() {
        return MachineMenu.OUTPUT_X - MachineMenu.INPUT_X - MachineMenu.COLUMNS * 18;
    }

    private static int barWidth() {
        return Math.max(8, Math.min(BAR_WIDTH, gap() - 8));
    }

    private static int barX() {
        return MachineMenu.INPUT_X + MachineMenu.COLUMNS * 18 - 1 + (gap() - barWidth()) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ArfKit.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (picker.isOpen()) {
            ArfKit.slots(graphics, leftPos, topPos, menu.slots.stream().filter(slot -> slot.container instanceof Inventory).toList());
            graphics.pose().pushPose();
            graphics.pose().translate(leftPos, topPos, 0);
            picker.render(graphics, mouseX - leftPos, mouseY - topPos);
            graphics.pose().popPose();
            return;
        }
        ArfKit.slots(graphics, leftPos, topPos, menu.slots);
        markExtraItems(graphics);
        hints.update();
        hints.drawMissing(graphics, leftPos, topPos);
        int capacity = MachineData.capacity(menu.data());
        float energy = capacity > 0 ? Math.min(MachineData.energy(menu.data()), capacity) / (float) capacity : 0;
        if (showsEnergy()) {
            ArfKit.gauge(graphics, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, energy, ArfTokens.ACCENT);
        }
        ArfKit.progress(graphics, leftPos + barX(), topPos + MachineMenu.SLOTS_Y + 4, barWidth(), BAR_HEIGHT,
                menu.data().get(MachineData.PROGRESS) / (float) MachineData.PROGRESS_SCALE);
        if (menu.hasFuel()) {
            int burn = menu.data().get(MachineData.BURN);
            if (burn > 0) {
                flameRows = (int) Math.ceil(FLAME_SIZE * Math.min(1F, burn / (float) MachineData.PROGRESS_SCALE));
            }
            long now = Util.getMillis();
            fire.update(burn > 0, now);
            boolean isStill = MachineMotion.level() == ClientConfig.MachineMotion.STATIC;
            drawFlame(graphics, leftPos + FLAME_X, topPos + FLAME_Y, flameRows, isStill ? burn > 0 ? 1 : 0 : fire.level(), isStill ? 0 : now % 100_000 / 1000F);
        }
        if (menu.hasTank()) {
            FluidGauge.render(graphics, leftPos + TANK_X, topPos + GAUGE_Y, GAUGE_WIDTH, GAUGE_HEIGHT, fluid(),
                    menu.data().get(MachineData.FLUID_AMOUNT), menu.data().get(MachineData.FLUID_CAPACITY));
        }
    }

    private void markExtraItems(GuiGraphics graphics) {
        if (MachineData.status(menu.data()) == MachineStatus.EXTRA_ITEMS) {
            lockedRecipe().ifPresent(recipe -> menu.slots.subList(0, menu.layout().inputs()).stream()
                    .filter(slot -> slot.hasItem() && !recipe.uses(slot.getItem()))
                    .forEach(slot -> ArfKit.slot(graphics, leftPos + slot.x, topPos + slot.y, ArfKit.DANGER_TEXT)));
        }
    }

    /** A firebox machine with an empty buffer runs on fuel or rotation: an empty FE bar would only puzzle the player. */
    private boolean showsEnergy() {
        return !menu.hasFuel() || MachineData.energy(menu.data()) > 0;
    }

    /**
     * A pixel flame, unlit rows in a dim ember tone and the burning part from the bottom up, {@code level} of the way from
     * ember to fire. Its tongue sways with {@code seconds}, its foot stays on the coal.
     */
    private static void drawFlame(GuiGraphics graphics, int x, int y, int lit, float level, float seconds) {
        for (int row = 0; row < FLAME_SIZE; row++) {
            int half = FLAME_HALF_WIDTHS[row];
            int left = x + FLAME_SIZE / 2 - half;
            boolean burning = level > 0 && row >= FLAME_SIZE - lit;
            if (burning && row < FLAME_SIZE - 5) {
                left += Math.round(0.8F * level * (float) Math.sin(seconds * 8 + row * 0.7F));
            }
            int outer = burning ? FastColor.ARGB32.lerp(level, ArfTokens.PLUM_700, ArfTokens.BRAND_ORANGE_STRONG) : ArfTokens.PLUM_700;
            graphics.fill(left, y + row, left + 2 * half, y + row + 1, outer);
            if (burning && half > 2 && row > 3) {
                graphics.fill(left + 2, y + row, left + 2 * half - 2, y + row + 1,
                        FastColor.ARGB32.lerp(level, ArfTokens.PLUM_700, row > 9 ? ArfTokens.PLUM_50 : ArfTokens.TIER_5));
            }
        }
    }

    private Fluid fluid() {
        return BuiltInRegistries.FLUID.byId(menu.data().get(MachineData.FLUID_ID));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MachineStatus status = MachineData.status(menu.data());
        Component text = MachineData.statusText(menu.data());
        float statusWidth = ArfKit.width(text, ArfKit.Font.LABEL, ArfKit.CAPTION);
        boolean isPicking = picker.isOpen();
        ArfKit.containerTitle(graphics, isPicking ? Component.translatable("gui.arffornia.machine.recipe.choose") : title, titleLabelX, 5,
                imageWidth - 2 * titleLabelX - (isPicking ? backButton.getWidth() + ArfKit.PAD : 0));
        ArfKit.label(graphics, playerInventoryTitle, inventoryLabelX, inventoryLabelY, (int) (imageWidth - 2 * inventoryLabelX - statusWidth - 8));
        ArfKit.text(graphics, text, ArfKit.Font.LABEL, ArfKit.CAPTION, imageWidth - STATUS_RIGHT, inventoryLabelY,
                status == MachineStatus.RUNNING ? ArfTokens.TEXT : ArfTokens.ACCENT_TEXT, TutorialPaint.Align.RIGHT);
    }
}
