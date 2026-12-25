package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.machine.MachineData;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import fr.thegostsniperfr.arffornia.progression.Stages;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.MachineNeeds;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** What an open machine still needs ({@link MachineNeeds}) and its faded pictures in the empty input slots. */
public final class MachineHints {
    /** Between dark and light items, so coal and iron both stand out on it. */
    public static final int PLATE = ArfTokens.PLUM_500;
    private static final int VEIL = 0x40000000 | PLATE & 0xFFFFFF;

    private final MachineMenu menu;
    private List<ItemStack> readFrom = List.of();
    private int readLock;
    @Nullable
    private MachineNeeds needs;
    private List<ItemStack> shown = List.of();

    public MachineHints(MachineMenu menu) {
        this.menu = menu;
    }

    /** Reads the recipes again only when a slot of the machine or of the player, or the locked recipe, changed. */
    public void update() {
        List<ItemStack> now = menu.slots.stream().map(Slot::getItem).toList();
        int lock = menu.data().get(MachineData.RECIPE);
        if (lock == readLock && sameStacks(now, readFrom)) {
            return;
        }
        readLock = lock;
        readFrom = now.stream().map(ItemStack::copy).toList();
        needs = null;
        shown = List.of();
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        List<ItemStack> carried = menu.slots.stream().filter(slot -> slot.container instanceof Inventory).map(Slot::getItem).toList();
        List<ItemStack> held = readFrom.subList(0, menu.layout().inputs());
        List<RecipeHolder<MachineRecipe>> recipes = level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get());
        if (lock != 0) {
            recipes = menu.lockedRecipe(level.getRecipeManager()).stream().toList();
            List<RecipeHolder<MachineRecipe>> locked = recipes;
            held = held.stream().map(stack -> locked.stream().allMatch(holder -> holder.value().uses(stack)) ? stack : ItemStack.EMPTY).toList();
        }
        needs = MachineNeeds.of(recipes, menu.machineId(), menu.hasTank(), held, carried, MachineHints::isUnlocked).orElse(null);
        shown = needs == null ? List.of() : needs.shown(carried);
    }

    static boolean isUnlocked(MachineRecipe recipe) {
        return recipe.stage().isEmpty() || Stages.isUnlocked(SyncedProgressionState.get(), recipe.stage().get());
    }

    private static boolean sameStacks(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** The recipe being made or started; null when no recipe takes what the machine holds. */
    @Nullable
    public MachineRecipe recipe() {
        return needs == null ? null : needs.recipe().value();
    }

    public boolean isComplete() {
        return needs != null && needs.missing().isEmpty();
    }

    /** What is still to add, one stack per ingredient. */
    public List<ItemStack> missing() {
        return shown;
    }

    /** The missing ingredients, in order, over the empty input slots. */
    public void drawMissing(GuiGraphics graphics, int left, int top) {
        List<ItemStack> toDraw = new ArrayList<>(shown);
        for (Slot slot : menu.slots.subList(0, menu.layout().inputs())) {
            // an ingredient that only lacks a few more joins the stack already there: no second picture of it
            toDraw.removeIf(stack -> ItemStack.isSameItemSameComponents(stack, slot.getItem()));
        }
        for (Slot slot : menu.slots.subList(0, menu.layout().inputs())) {
            if (!slot.hasItem() && !toDraw.isEmpty()) {
                draw(graphics, toDraw.removeFirst(), left + slot.x, top + slot.y);
            }
        }
    }

    /** A faded item on the light plate, with its count when more than one is needed. */
    public static void draw(GuiGraphics graphics, ItemStack hint, int x, int y) {
        ArfKit.slotPlate(graphics, x, y, PLATE);
        graphics.renderFakeItem(hint, x, y);
        graphics.pose().pushPose();
        // over the hint item (about z 158), under the stack counts of the slots beside it (z 200)
        graphics.pose().translate(0, 0, 160);
        ArfKit.slotPlate(graphics, x, y, VEIL);
        graphics.pose().popPose();
        graphics.renderItemDecorations(Minecraft.getInstance().font, hint, x, y);
    }
}
