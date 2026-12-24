package fr.thegostsniperfr.arffornia.client.recipe;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.grids.OtherModGrids;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.recipe.staged.StagedCraftingRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The crafting table, the inventory grid and AE2's pattern terminal show what a milestone-locked recipe would give: the result dimmed under a
 * padlock in the empty output slot, and on hover why it is locked. Read from the synced recipes and progression; the
 * server alone decides.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class LockedCraftPreview {
    public record Locked(ItemStack result, Component reason) {
    }

    private static List<ItemStack> lastGrid = List.of();
    @Nullable
    private static ProgressionSnapshot lastProgression;
    @Nullable
    private static RecipeManager lastRecipes;
    private static Optional<Locked> last = Optional.empty();
    @Nullable
    private static Locked forTests;

    private LockedCraftPreview() {
    }

    /** GUI lint: shows {@code locked} in any crafting screen with its reason open, whatever the grid holds. */
    public static void showForTests(@Nullable Locked locked) {
        forTests = locked;
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        Optional<OtherModGrids.Grid> grid = gridOf(screen.getMenu());
        if (grid.isEmpty()) {
            return;
        }
        Slot result = grid.get().result();
        Optional<Locked> locked = forTests != null ? Optional.of(forTests) : result.hasItem() ? Optional.empty() : lockedFor(grid.get());
        if (locked.isEmpty()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int x = screen.getGuiLeft() + result.x;
        int y = screen.getGuiTop() + result.y;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(RenderType.guiGhostRecipeOverlay(), x - 4, y - 4, x + 20, y + 20, 0x30FF0000);
        g.renderFakeItem(locked.get().result(), x, y);
        g.pose().translate(0, 0, 200);
        g.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, 0x808B8B8B);
        Padlock.draw(g, x + 9, y + 8, true);
        g.pose().popPose();
        boolean hovered = event.getMouseX() >= x - 4 && event.getMouseX() < x + 20 && event.getMouseY() >= y - 4 && event.getMouseY() < y + 20;
        Font font = Minecraft.getInstance().font;
        List<Component> lines = List.of(
                locked.get().result().getHoverName().copy().withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.arffornia.staged.locked").withStyle(ChatFormatting.RED),
                locked.get().reason().copy().withStyle(ChatFormatting.WHITE));
        if (hovered) {
            g.renderComponentTooltip(font, lines, event.getMouseX(), event.getMouseY());
        } else if (forTests != null && fitsRightOf(font, lines, x + 8, screen.width)) {
            g.renderComponentTooltip(font, lines, x + 8, y + 8);
        }
    }

    /** GUI lint shows the reason only where it does not cover the screen, as a hovering player would see it at that size. */
    private static boolean fitsRightOf(Font font, List<Component> lines, int mouseX, int screenWidth) {
        int width = (int) Math.ceil(lines.stream().mapToDouble(line -> font.getSplitter().stringWidth(line)).max().orElse(0));
        return mouseX + 12 + width + 4 <= screenWidth;
    }

    private static Optional<OtherModGrids.Grid> gridOf(AbstractContainerMenu menu) {
        if (!(menu instanceof CraftingMenu) && !(menu instanceof InventoryMenu)) {
            return OtherModGrids.patternGrid(menu);
        }
        RecipeBookMenu<?, ?> book = (RecipeBookMenu<?, ?>) menu;
        int result = book.getResultSlotIndex();
        List<ItemStack> items = new ArrayList<>();
        for (int slot = 0; slot < book.getGridWidth() * book.getGridHeight(); slot++) {
            items.add(menu.getSlot(result + 1 + slot).getItem());
        }
        return Optional.of(new OtherModGrids.Grid(menu.getSlot(result), book.getGridWidth(), book.getGridHeight(), items));
    }

    private static Optional<Locked> lockedFor(OtherModGrids.Grid shown) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) {
            return Optional.empty();
        }
        List<ItemStack> grid = shown.items();
        ProgressionSnapshot progression = SyncedProgressionState.get();
        RecipeManager recipes = level.getRecipeManager();
        if (ItemStack.listMatches(grid, lastGrid) && progression == lastProgression && recipes == lastRecipes) {
            return last;
        }
        lastGrid = grid.stream().map(ItemStack::copy).toList();
        lastProgression = progression;
        lastRecipes = recipes;
        last = Optional.empty();
        if (grid.stream().allMatch(ItemStack::isEmpty)) {
            return last;
        }
        CraftingInput input = CraftingInput.of(shown.width(), shown.height(), grid);
        for (RecipeHolder<?> holder : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (holder.value() instanceof StagedCraftingRecipe staged && !staged.isUnlockedFor(progression) && staged.inner().matches(input, level)) {
                last = Optional.of(new Locked(staged.inner().assemble(input, level.registryAccess()), staged.lockReason(mc.options.languageCode)));
                break;
            }
        }
        return last;
    }
}
