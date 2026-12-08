package fr.thegostsniperfr.arffornia.client.screen;

import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.jei.ArfforniaJeiPlugin;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.network.ServerboundSelectRecipePacket;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.screen.CrafterMenu;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class CrafterScreen extends AbstractContainerScreen<CrafterMenu> implements fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost {
    private static final int LIST_W = 80;
    private static final Pattern MOD_ID_PATTERN = Pattern.compile("@(\\w*)");

    private static final int RECIPE_ROWS = 7;
    private static final int RECIPE_COLUMNS = 4;
    private final int recipesPerPage = RECIPE_ROWS * RECIPE_COLUMNS;

    private EditBox searchBox;
    private ArfButton nextPageButton;
    private ArfButton prevPageButton;
    private List<RecipeHolder<MachineRecipe>> filteredRecipes = new ArrayList<>();
    private int currentPage = 0;
    private String lastSearch = "";

    private float smoothedEnergy;
    private boolean firstTick = true;

    public CrafterScreen(CrafterMenu pMenu, Inventory pPlayerInventory, Component pTitle) {
        super(pMenu, pPlayerInventory, pTitle);
        this.imageWidth = 80 + 176;
        this.imageHeight = 166;
        this.smoothedEnergy = 0;
    }

    @Override
    public int[] tutorialWidget(String id) {
        return "recipe_list".equals(id) ? new int[] {leftPos + 7, topPos + 17, RECIPE_COLUMNS * 18, RECIPE_ROWS * 18} : null;
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = ArfKit.clearOfSidebar(this.leftPos, this.topPos, this.imageHeight, this.height);
        int x = this.leftPos;
        int y = this.topPos;

        this.titleLabelX = LIST_W + 8;
        this.inventoryLabelX = 80 + 8;
        this.inventoryLabelY = this.imageHeight - 94;

        this.searchBox = new EditBox(this.font, x + 10, y + 150, 64, 10, Component.translatable("gui.arffornia.search_hint"));
        this.searchBox.setMaxLength(50);
        this.searchBox.setBordered(false);
        this.searchBox.setVisible(true);
        this.searchBox.setTextColor(ArfTokens.TEXT);
        this.searchBox.setHint(Component.translatable("gui.arffornia.search_hint").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        this.addWidget(this.searchBox);
        this.setInitialFocus(this.searchBox);

        this.prevPageButton = addRenderableWidget(new ArfButton(x + 7, y + 3, 16, 12, Component.literal("<"), ArfKit.Variant.GHOST, (btn) -> {
            if (currentPage > 0) {
                currentPage--;
                updatePageButtons();
            }
        }));

        this.nextPageButton = addRenderableWidget(new ArfButton(x + 63, y + 3, 16, 12, Component.literal(">"), ArfKit.Variant.GHOST, (btn) -> {
            if ((currentPage + 1) * recipesPerPage < filteredRecipes.size()) {
                currentPage++;
                updatePageButtons();
            }
        }));

        updateFilteredRecipes();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (this.searchBox != null && !this.searchBox.getValue().equals(lastSearch)) {
            lastSearch = this.searchBox.getValue();
            updateFilteredRecipes();
        }

        float targetEnergy = this.menu.getEnergy();

        if (this.firstTick) {
            this.smoothedEnergy = targetEnergy;
            this.firstTick = false;
        } else {
            this.smoothedEnergy += (targetEnergy - this.smoothedEnergy) * 0.4F;
        }
    }

    @Override
    public void render(GuiGraphics pGuiGraphics, int pMouseX, int pMouseY, float pPartialTick) {
        super.render(pGuiGraphics, pMouseX, pMouseY, pPartialTick);
        if (this.searchBox != null) {
            this.searchBox.render(pGuiGraphics, pMouseX, pMouseY, pPartialTick);
        }
        this.renderTooltip(pGuiGraphics, pMouseX, pMouseY);
    }

    private static Component formatEnergy(int energy) {
        if (energy >= 1_000) {
            return Component.translatable("gui.arffornia.energy.kfe", String.format(Locale.ROOT, "%.2f", energy / 1_000.0));
        }

        return Component.translatable("gui.arffornia.energy.fe", energy);
    }

    public int getScaledEnergy() {
        int capacity = this.menu.getCapacity();
        int energyBarSize = 60;
        if (capacity == 0) return 0;
        return Math.min(energyBarSize, (int) ((this.smoothedEnergy * energyBarSize) / capacity));
    }

    @Override
    protected void renderBg(GuiGraphics pGuiGraphics, float pPartialTick, int pMouseX, int pMouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        ArfKit.panel(pGuiGraphics, x, y, this.imageWidth, this.imageHeight);
        pGuiGraphics.fill(x + LIST_W + 3, y + 8, x + LIST_W + 4, y + this.imageHeight - 8, ArfTokens.BORDER);
        ArfKit.well(pGuiGraphics, x + 7, y + 147, 72, 14);
        ArfKit.slots(pGuiGraphics, x, y, this.menu.slots);
        for (int i = CrafterMenu.LAYOUT.inputs(); i < CrafterMenu.LAYOUT.inputs() + CrafterMenu.LAYOUT.outputs(); i++) {
            ArfKit.slotSelected(pGuiGraphics, x + this.menu.slots.get(i).x, y + this.menu.slots.get(i).y);
        }

        ArfKit.progress(pGuiGraphics, x + LIST_W + 76, y + 39, 24, 8, this.menu.getScaledProgress() / (float) CrafterMenu.PROGRESS_ARROW_WIDTH);
        int capacity = this.menu.getCapacity();
        ArfKit.gauge(pGuiGraphics, x + LIST_W + 157, y + 12, 14, 62, capacity > 0 ? this.smoothedEnergy / capacity : 0, ArfTokens.ACCENT);

        renderRecipeList(pGuiGraphics, pMouseX, pMouseY);
    }

    private void renderRecipeList(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        int startIndex = currentPage * recipesPerPage;

        for (int i = 0; i < recipesPerPage; i++) {
            int row = i % RECIPE_ROWS;
            int col = i / RECIPE_ROWS;
            int recipeX = x + 7 + (col * 18);
            int recipeY = y + 17 + (row * 18);
            int recipeIndex = startIndex + i;
            if (recipeIndex >= filteredRecipes.size()) {
                ArfKit.well(guiGraphics, recipeX, recipeY, 18, 18);
                continue;
            }

            RecipeHolder<MachineRecipe> recipe = filteredRecipes.get(recipeIndex);
            if (this.menu.blockEntity.isRecipeSelected(recipe.id())) {
                ArfKit.slotSelected(guiGraphics, recipeX + 1, recipeY + 1);
            } else {
                ArfKit.well(guiGraphics, recipeX, recipeY, 18, 18);
            }

            ItemStack resultStack = recipe.value().mainResult();
            guiGraphics.renderItem(resultStack, recipeX + 1, recipeY + 1);
            guiGraphics.renderItemDecorations(this.font, resultStack, recipeX + 1, recipeY + 1);

            if (isMouseOver(mouseX, mouseY, recipeX, recipeY, 18, 18)) {
                guiGraphics.renderTooltip(this.font, resultStack.getHoverName(), mouseX, mouseY);
            }
        }

        if (isMouseOver(mouseX, mouseY, leftPos + LIST_W + 157, topPos + 12, 14, 62)) {
            Component energyText = formatEnergy(this.menu.getEnergy());
            Component capacityText = formatEnergy(this.menu.getCapacity());
            guiGraphics.renderTooltip(this.font, Component.translatable("gui.arffornia.energy.tooltip", energyText, capacityText), mouseX, mouseY);
        }

        int totalPages = Math.max(1, (int) Math.ceil((double) filteredRecipes.size() / recipesPerPage));
        Component pageText = Component.translatable("gui.arffornia.page", currentPage + 1, totalPages);
        ArfKit.centredText(guiGraphics, ArfKit.fit(pageText, ArfKit.Font.LABEL, ArfKit.CAPTION, 36), ArfKit.Font.LABEL, ArfKit.CAPTION,
                x + 43, y + 3, 12, ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
    }

    private void updateFilteredRecipes() {
        String rawSearchText = searchBox.getValue().toLowerCase(Locale.ROOT);
        currentPage = 0;

        if (rawSearchText.isEmpty()) {
            filteredRecipes = new ArrayList<>(this.menu.availableRecipes);
            updatePageButtons();
            return;
        }

        Matcher modMatcher = MOD_ID_PATTERN.matcher(rawSearchText);
        String modFilter = null;
        if (modMatcher.find()) {
            modFilter = modMatcher.group(1);
            rawSearchText = modMatcher.replaceAll("").trim();
        }

        final String finalSearchText = rawSearchText.replace("_", " ");
        final String finalModFilter = modFilter;

        this.filteredRecipes = this.menu.availableRecipes.stream().filter(recipe -> {
            boolean modMatches = true;
            if (finalModFilter != null && !finalModFilter.isEmpty()) {
                modMatches = recipe.value().results().stream()
                        .anyMatch(result -> BuiltInRegistries.ITEM.getKey(result.getItem()).getNamespace().startsWith(finalModFilter));
            }

            boolean nameMatches = true;
            if (!finalSearchText.isEmpty()) {
                nameMatches = recipe.value().results().stream().anyMatch(result -> {
                    String displayName = result.getHoverName().getString().toLowerCase(Locale.ROOT);
                    String registryName = BuiltInRegistries.ITEM.getKey(result.getItem()).getPath().replace("_", " ");

                    return displayName.contains(finalSearchText) || registryName.contains(finalSearchText);
                });
            }
            return modMatches && nameMatches;
        }).collect(Collectors.toList());

        updatePageButtons();
    }

    private void updatePageButtons() {
        this.prevPageButton.active = currentPage > 0;
        this.nextPageButton.active = (currentPage + 1) * recipesPerPage < filteredRecipes.size();
    }

    @Override
    public boolean mouseClicked(double pMouseX, double pMouseY, int pButton) {
        int x = this.leftPos;
        int y = this.topPos;
        int startIndex = currentPage * recipesPerPage;

        for (int i = 0; i < recipesPerPage; i++) {
            int recipeIndex = startIndex + i;
            if (recipeIndex >= filteredRecipes.size()) break;

            int row = i % RECIPE_ROWS;
            int col = i / RECIPE_ROWS;
            int recipeX = x + 7 + (col * 18);
            int recipeY = y + 17 + (row * 18);

            if (isMouseOver(pMouseX, pMouseY, recipeX, recipeY, 18, 18)) {
                RecipeHolder<MachineRecipe> clickedRecipe = filteredRecipes.get(recipeIndex);

                if (pButton == 0) { // Left Click
                    Optional<ResourceLocation> selection = this.menu.blockEntity.isRecipeSelected(clickedRecipe.id())
                            ? Optional.empty() : Optional.of(clickedRecipe.id());
                    PacketDistributor.sendToServer(new ServerboundSelectRecipePacket(this.menu.blockEntity.getBlockPos(), selection));
                    this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                } else if (pButton == 2) { // Middle Click
                    if (ArfforniaJeiPlugin.RUNTIME != null) {
                        ItemStack resultStack = clickedRecipe.value().mainResult();
                        ArfforniaJeiPlugin.RUNTIME.getRecipesGui().show(
                                ArfforniaJeiPlugin.RUNTIME.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, resultStack)
                        );
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(pMouseX, pMouseY, pButton);
    }

    @Override
    protected void renderLabels(GuiGraphics pGuiGraphics, int pMouseX, int pMouseY) {
        ArfKit.label(pGuiGraphics, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 160);

        Component title = this.menu.blockEntity.getSelectedRecipe()
                .<Component>map(recipe -> recipe.value().mainResult().getHoverName())
                .orElse(this.title);
        boolean selected = this.menu.blockEntity.getSelectedRecipe().isPresent();
        ArfKit.text(pGuiGraphics, ArfKit.fit(title, ArfKit.Font.UI, ArfKit.BODY, 160), ArfKit.Font.UI, ArfKit.BODY, this.titleLabelX, 5,
                selected ? ArfTokens.ACCENT_TEXT : ArfTokens.TEXT, TutorialPaint.Align.LEFT);
    }

    private boolean isMouseOver(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    public boolean keyPressed(int pKeyCode, int pScanCode, int pModifiers) {
        if (pKeyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.minecraft.player.closeContainer();
            return true;
        }

        if (this.searchBox.isFocused()) {
            return this.searchBox.keyPressed(pKeyCode, pScanCode, pModifiers);
        }

        return super.keyPressed(pKeyCode, pScanCode, pModifiers);
    }
}