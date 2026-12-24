package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.KineticDrive;
import fr.thegostsniperfr.arffornia.machine.accelerator.DetectorBlock;
import fr.thegostsniperfr.arffornia.multiblock.MachineSheet;
import fr.thegostsniperfr.arffornia.multiblock.MachineWork;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinition;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.recipe.MachineRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** What to bring to each port of the machine: what goes in, what makes it run, what comes out. */
final class ConnectTab {
    private static final int ROW = 31;
    private static final int LINES = 3;
    private static final int LINE = 10;
    /** A sheet drawn at a smaller scale than it was laid out at has slightly wider text, which may wrap once more. */
    private static final int WRAP_SLACK = 4;
    private static final List<PortKind> ORDER = List.of(PortKind.ITEM_INPUT, PortKind.FIREBOX, PortKind.ENERGY_INPUT, PortKind.FLUID_INPUT, PortKind.ITEM_OUTPUT, PortKind.FLUID_OUTPUT);

    private ConnectTab() {
    }

    /** A drive that is no port of ours, the Create one, comes where the firebox would. */
    private static int order(Block block) {
        return ORDER.indexOf(block instanceof PortBlock port ? port.kind() : PortKind.FIREBOX);
    }

    static void add(MachineSheetScreen screen) {
        MachineSheet sheet = screen.sheet();
        Block controller = sheet.plan().definition().trigger();
        List<Block> blocks = Stream.concat(sheet.ports().stream().map(port -> port.block().state().getBlock()).filter(block -> block != controller), sheet.extras().stream())
                .distinct().sorted(Comparator.comparingInt(ConnectTab::order)).toList();
        Component notice = notice(sheet);
        int top = screen.bodyY();
        draw(screen, notice, top);
        int y = top + 4 + LINE * notice(notice, screen.sideWidth() - WRAP_SLACK).size();
        Optional<MachineRecipe> example = MachineWork.first(Minecraft.getInstance().level.getRecipeManager(), sheet.plan().definition());
        for (Block block : blocks) {
            Component how = how(sheet, block, example);
            int height = ROW + LINE * Math.max(0, lines(how, screen.sideWidth() - WRAP_SLACK).size() - LINES + 1);
            screen.add(new SheetButton(screen.sideX(), y, screen.sideWidth(), height, PortLabels.name(block, sheet.plan().definition()), (g, button, isLit) -> row(g, button, block, how, isLit || screen.isSelected(block)),
                    () -> screen.point(block)).lights(block));
            y += height + 1;
        }
    }

    /** What comes before the ports: when to use them, or why they are of no use. */
    private static Component notice(MachineSheet sheet) {
        MultiblockDefinition machine = sheet.plan().definition();
        return Component.translatable("gui.arffornia.guide.start" + (!MachineWork.hasWork(Minecraft.getInstance().level.getRecipeManager(), machine) ? ".no_recipe"
                : machine.master() instanceof DetectorBlock ? ".detector" : ""));
    }

    private static List<FormattedText> notice(Component notice, int width) {
        return ArfKit.wrap(notice, ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, width, LINES);
    }

    private static void draw(MachineSheetScreen screen, Component notice, int top) {
        screen.draw((g, mouseX, mouseY, partialTick) -> TutorialPaint.lines(g, notice(notice, screen.sideWidth()), ArfKit.CAPTION, LINE, screen.sideX(), top + 1, ArfPlate.TEXT,
                TutorialPaint.Align.LEFT));
    }

    private static Component how(MachineSheet sheet, Block block, Optional<MachineRecipe> example) {
        if (example.isPresent() && block instanceof PortBlock port && port.kind() == PortKind.ITEM_INPUT) {
            return say(sheet, "put", list(example.get().ingredients().stream().map(ingredient -> MachineWork.known(ingredient.getItems())).toList()));
        }
        if (example.isPresent() && block instanceof PortBlock port && port.kind() == PortKind.ITEM_OUTPUT) {
            return say(sheet, "get", list(example.get().results()));
        }
        boolean isDrive = sheet.drive().filter(drive -> drive == block).isPresent();
        if (!isDrive) {
            return say(sheet, BuiltInRegistries.BLOCK.getKey(block).getPath());
        }
        if (!(block instanceof PortBlock port)) {
            return say(sheet, "rotation", KineticDrive.MIN_RPM);
        }
        List<MachineRecipe> recipes = RecipeTab.recipes(sheet);
        if (recipes.isEmpty()) {
            return say(sheet, BuiltInRegistries.BLOCK.getKey(block).getPath());
        }
        return port.kind() == PortKind.FIREBOX ? say(sheet, "fire", Math.max(1, recipes.stream().mapToInt(RecipeTab::craftsPerCoal).max().orElseThrow()))
                : say(sheet, "energy", RecipeTab.number(recipes.stream().mapToInt(MachineRecipe::energy).min().orElseThrow()));
    }

    /** What {@code block} is for in this machine. */
    static Component about(MachineSheet sheet, Block block) {
        return say(sheet, BuiltInRegistries.BLOCK.getKey(block).getPath());
    }

    /** That the machine does without {@code block}, and what it adds where the machine says so. */
    static Component optional(MachineSheet sheet, Block block) {
        String own = "gui.arffornia.guide.optional." + sheet.plan().definition().id().getPath() + "." + BuiltInRegistries.BLOCK.getKey(block).getPath();
        return Component.translatable(Language.getInstance().has(own) ? own : "gui.arffornia.guide.optional");
    }

    private static Component list(List<ItemStack> stacks) {
        return ComponentUtils.formatList(stacks, stack -> Component.translatable("gui.arffornia.guide.start.count", stack.getCount(), stack.getHoverName()));
    }

    /** What the machine says of this port, or what holds for every machine. */
    private static Component say(MachineSheet sheet, String port, Object... values) {
        String own = "gui.arffornia.guide.connect." + sheet.plan().definition().id().getPath() + "." + port;
        return Component.translatable(Language.getInstance().has(own) ? own : "gui.arffornia.guide.connect." + port, values);
    }

    private static List<FormattedText> lines(Component how, int width) {
        return ArfKit.wrap(how, ArfKit.Font.TEXT, ArfKit.CAPTION, width - PlanIcons.itemSize(20) - 10, LINES);
    }

    private static void row(GuiGraphics g, SheetButton button, Block block, Component how, boolean isLit) {
        int x = button.getX(), y = button.getY(), height = button.getHeight();
        g.fill(x, y, x + button.getWidth(), y + height, isLit ? MachineSheetScreen.ROW_LIT : MachineSheetScreen.ROW_FILL);
        float icon = PlanIcons.itemSize(20);
        TutorialPaint.item(g, new ItemStack(block), x + 3 + icon / 2, y + height / 2F, icon);
        float left = x + 8 + icon;
        List<FormattedText> lines = lines(how, button.getWidth());
        float top = y + (height - LINE * (1 + lines.size())) / 2F;
        ArfKit.text(g, button.getMessage(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, left, top, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
        TutorialPaint.lines(g, lines, ArfKit.CAPTION, LINE, left, top + LINE, ArfPlate.SOFT, TutorialPaint.Align.LEFT);
    }
}
