package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.jei.RecipeCard;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import java.text.NumberFormat;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

/** The recipes of the machine on JEI's own cards, and the numbers the other tabs take from them. */
final class RecipeTab {
    private static final int NAV = 14;
    private static final int NAV_W = 18;
    private static final int CARD_GAP = 3;

    private RecipeTab() {
    }

    /** The quickest recipe of each product, in the order of their names in the data. */
    static List<MachineRecipe> recipes(MachineSheet sheet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return List.of();
        }
        Map<Item, MachineRecipe> byProduct = new LinkedHashMap<>();
        minecraft.level.getRecipeManager().getAllRecipesFor(ModRecipes.MACHINE_TYPE.get()).stream()
                .filter(holder -> holder.value().machine().equals(sheet.plan().definition().id()) && !holder.value().results().isEmpty())
                .sorted(Comparator.comparing(RecipeHolder::id))
                .forEach(holder -> byProduct.merge(holder.value().mainResult().getItem(), holder.value(), (known, other) -> other.time() < known.time() ? other : known));
        return List.copyOf(byProduct.values());
    }

    static Component number(int value) {
        String code = Minecraft.getInstance().options.languageCode;
        // the thin space French numbers use is missing from the font
        return Component.translatable("gui.arffornia.plan.count", NumberFormat.getIntegerInstance(Locale.forLanguageTag(code.replace('_', '-'))).format(value).replace('\u202F', '\u00A0'));
    }

    static int craftsPerCoal(MachineRecipe recipe) {
        return coalTicks() / recipe.time();
    }

    private static int coalTicks() {
        return new ItemStack(Items.COAL).getBurnTime(RecipeType.SMELTING);
    }

    /** A tag nothing fills and some custom ingredients have no item to show. */
    static ItemStack first(ItemStack[] items) {
        return items.length == 0 ? ItemStack.EMPTY : items[0];
    }

    /** JEI's cards, as many as fit, a page at a time as in JEI. */
    static void add(MachineSheetScreen screen, List<RecipeCard> cards, int asked) {
        int x = screen.sideX(), width = screen.sideWidth();
        int top = screen.bodyY() + NAV + CARD_GAP;
        int widest = cards.stream().mapToInt(RecipeCard::width).max().orElse(width);
        float scale = Math.min(1, width / (float) widest);
        int height = (int) Math.ceil(cards.stream().mapToInt(RecipeCard::height).max().orElse(1) * scale);
        int perPage = Math.max(1, (screen.bodyBottom() - top + CARD_GAP) / (height + CARD_GAP));
        int pages = Math.ceilDiv(cards.size(), perPage);
        int page = Math.min(asked, pages - 1);
        if (pages > 1) {
            screen.add(turn(x, screen.bodyY(), "<", "gui.arffornia.guide.previous", () -> screen.showRecipes(Math.floorMod(page - 1, pages))));
            screen.add(turn(x + width - NAV_W, screen.bodyY(), ">", "gui.arffornia.guide.next", () -> screen.showRecipes(Math.floorMod(page + 1, pages))));
        }
        Component count = pages > 1 ? Component.translatable("gui.arffornia.guide.held_of", page + 1, pages) : screen.title();
        screen.draw((g, mouseX, mouseY, partialTick) -> ArfKit.centredText(g, count, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + width / 2F, screen.bodyY(), NAV,
                ArfPlate.TEXT, TutorialPaint.Align.CENTER));
        List<RecipeCard> shown = cards.subList(page * perPage, Math.min(cards.size(), (page + 1) * perPage));
        for (int i = 0; i < shown.size(); i++) {
            RecipeCard card = shown.get(i);
            int left = x + (int) (width - card.width() * scale) / 2;
            screen.addCard(new CardArea(card, left, top + i * (height + CARD_GAP), scale, step -> screen.showRecipes(Math.floorMod(page + step, pages))));
        }
    }

    private static SheetButton turn(int x, int y, String sign, String key, Runnable action) {
        return new SheetButton(x, y, NAV_W, NAV, Component.translatable(key), (g, button, isLit) -> ArfPlate.button(g, button.getX(), button.getY(), button.getWidth(),
                button.getHeight(), Component.translatable("gui.arffornia.plan.count", sign), false, isLit), action);
    }

    /** A card of JEI's as a control of ours: it is drawn, tipped and clicked by JEI. */
    static final class CardArea extends AbstractWidget {
        private final RecipeCard card;
        private final float scale;
        private final IntConsumer turnPage;

        private CardArea(RecipeCard card, int x, int y, float scale, IntConsumer turnPage) {
            super(x, y, (int) (card.width() * scale), (int) (card.height() * scale), Component.translatable("gui.arffornia.guide.tab.recipes"));
            this.card = card;
            this.scale = scale;
            this.turnPage = turnPage;
            card.moveTo(Math.round(x / scale), Math.round(y / scale));
        }

        void tick() {
            card.tick();
        }

        private void scaled(GuiGraphics g, Runnable drawn) {
            g.pose().pushPose();
            g.pose().scale(scale, scale, 1);
            drawn.run();
            g.pose().popPose();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            scaled(g, () -> card.draw(g, (int) (mouseX / scale), (int) (mouseY / scale)));
        }

        void renderOver(GuiGraphics g, int mouseX, int mouseY) {
            scaled(g, () -> card.drawOver(g, (int) (mouseX / scale), (int) (mouseY / scale)));
        }

        boolean key(int key, int scan, double mouseX, double mouseY) {
            return isHovered() && card.key(key, scan, mouseX / scale, mouseY / scale);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return isMouseOver(mouseX, mouseY) && card.click(mouseX / scale, mouseY / scale, button);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            turnPage.accept(scrollY > 0 ? -1 : 1);
            return true;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
