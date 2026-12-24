package fr.thegostsniperfr.arffornia.client.guide;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.HudPlacement;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfPlate;
import fr.thegostsniperfr.arffornia.client.gui.FitScale;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockHologram;
import fr.thegostsniperfr.arffornia.client.multiblock.PartNames;
import fr.thegostsniperfr.arffornia.client.multiblock.PlanIcons;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialHud;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.config.ClientConfig.HudCorner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Draws the {@link PinnedList} in the corner of the current goal, next to it. Sizes are GUI pixels. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class PinnedHud {
    private static final float MAX_SHARE = 0.3F;
    private static final int SMALLEST_SCALE = 2;
    private static final int GAP = 3;
    /** Vanilla's bottom HUD: hotbar, XP bar, hearts, food, armor and air. */
    private static final int HOTBAR_CLEARANCE = 60;
    private static final float TITLE = 11;
    private static final int HEAD = 29;
    private static final int FOOT = 5;
    private static final int PAD = 6;
    private static final int ROW = 13;
    private static final int COLUMN_GAP = 8;

    @Nullable
    private static Laid laid;

    private PinnedHud() {
    }

    /** Last, as it is placed clear of the goal and the tutorial's chip where they are drawn in this same frame. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        PinnedList.Content content = PinnedList.content();
        if (content == null || minecraft.player == null || minecraft.options.hideGui || minecraft.screen != null && !(minecraft.screen instanceof ChatScreen)
                || TutorialCamera.active() || isTutorialGuiding() || content.kind() == PinnedList.Kind.BLOCKS && MultiblockHologram.isListingParts()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        HudCorner corner = ClientConfig.TARGET_HUD_CORNER.get();
        boolean isAtBottom = corner == HudCorner.BOTTOM_LEFT || corner == HudCorner.BOTTOM_RIGHT;
        float taken = taken(g, isAtBottom);
        int room = (int) (g.guiHeight() - taken - (isAtBottom ? GAP : HOTBAR_CLEARANCE));
        int scale = Math.max(1, (int) minecraft.getWindow().getGuiScale());
        if (laid == null || !laid.isFor(content, minecraft.getWindow().getWidth(), scale, room)) {
            laid = Laid.of(content, minecraft.getWindow().getWidth(), scale, room);
        }
        float fit = laid.scale / (float) scale;
        int[] at = HudPlacement.position(corner, ClientConfig.TARGET_HUD_OFFSET_X.get(), (int) Math.ceil(taken / fit), laid.width, laid.height,
                Math.round(g.guiWidth() / fit), Math.round(g.guiHeight() / fit));
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1);
        FitScale.enter(fit);
        laid.draw(g, at[0], at[1]);
        FitScale.exit();
        g.pose().popPose();
    }

    /** A tutorial step has its own list of what to get. */
    private static boolean isTutorialGuiding() {
        return TutorialClient.INSTANCE.step() != null && TutorialClient.INSTANCE.step().visible();
    }

    /** How much of the window's height the goal, the tutorial's chip and, at the bottom, vanilla's HUD take from the corner's edge. */
    private static float taken(GuiGraphics g, boolean isAtBottom) {
        float taken = isAtBottom ? Math.max(HOTBAR_CLEARANCE, ClientConfig.TARGET_HUD_OFFSET_Y.get()) : ClientConfig.TARGET_HUD_OFFSET_Y.get();
        for (ToastClearance.Area area : new ToastClearance.Area[]{TutorialHud.targetLineArea(), TutorialHud.trackerArea()}) {
            if (area != null) {
                taken = Math.max(taken, GAP + (isAtBottom ? g.guiHeight() - area.y() : area.y() + area.h()));
            }
        }
        return taken;
    }

    private static Component name(Item item) {
        return item instanceof BlockItem placed ? PartNames.of(placed.getBlock()) : item.getDescription();
    }

    private record Row(ItemStack item, Component name, Component count, boolean isEnough) {
        static Row of(Stock.Need need) {
            return new Row(new ItemStack(need.item()), PinnedHud.name(need.item()), Component.translatable("gui.arffornia.guide.held_of", need.held(), need.wanted()), need.lacking() == 0);
        }
    }

    /** The list laid out at the largest whole scale, up to the player's, where it stays under 30 % of the window's width and in its height. */
    private static final class Laid {
        private final PinnedList.Content content;
        private final String language = Minecraft.getInstance().options.languageCode;
        private final int windowWidth;
        private final int asked;
        private final int room;
        private final int scale;
        private final Component title;
        private final Component caption;
        private final float icon;
        private final int rowHeight;
        private final List<Row> rows;
        @Nullable
        private final Component more;
        private final int width;
        private final int height;

        static Laid of(PinnedList.Content content, int windowWidth, int asked, int room) {
            for (int scale = asked; scale > 1; scale--) {
                Laid laid = new Laid(content, windowWidth, asked, room, scale);
                if (laid.width * scale <= windowWidth * MAX_SHARE && (laid.more == null || scale <= SMALLEST_SCALE)) {
                    return laid;
                }
            }
            return new Laid(content, windowWidth, asked, room, 1);
        }

        private Laid(PinnedList.Content content, int windowWidth, int asked, int room, int scale) {
            this.content = content;
            this.windowWidth = windowWidth;
            this.asked = asked;
            this.room = room;
            this.scale = scale;
            float fit = scale / (float) asked;
            FitScale.enter(fit);
            title = content.machine().master().getName();
            caption = Component.translatable(content.kind() == PinnedList.Kind.BLOCKS ? "gui.arffornia.guide.pinned"
                    : content.needs().isEmpty() ? "gui.arffornia.guide.have_all" : "gui.arffornia.guide.materials.title");
            icon = PlanIcons.itemSize(12);
            rowHeight = Math.max(ROW, (int) Math.ceil(icon));
            int fitting = Math.max(1, (int) (room / fit - HEAD - FOOT) / rowHeight);
            int shown = content.needs().size() <= fitting ? content.needs().size() : Math.max(1, fitting - 1);
            rows = content.needs().stream().limit(shown).map(Row::of).toList();
            more = shown == content.needs().size() ? null : Component.translatable("gui.arffornia.guide.pinned.more", content.needs().size() - shown);
            float widest = Math.max(ArfKit.width(title, ArfKit.Font.DISPLAY, TITLE), ArfKit.width(caption, ArfKit.Font.TEXT, ArfKit.CAPTION));
            for (Row row : rows) {
                widest = Math.max(widest, icon + 4 + ArfKit.width(row.name(), ArfKit.Font.TEXT, ArfKit.CAPTION) + COLUMN_GAP + ArfKit.width(row.count(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION));
            }
            FitScale.exit();
            width = (int) Math.ceil(widest) + 2 * PAD;
            height = HEAD + (rows.size() + (more == null ? 0 : 1)) * rowHeight + FOOT;
        }

        boolean isFor(PinnedList.Content content, int windowWidth, int asked, int room) {
            return this.content == content && language.equals(Minecraft.getInstance().options.languageCode) && this.windowWidth == windowWidth && this.asked == asked && this.room == room;
        }

        void draw(GuiGraphics g, int x, int y) {
            ArfPlate.plate(g, x, y, width, height, 4, ArfPlate.EDGE);
            float left = x + PAD;
            ArfKit.text(g, title, ArfKit.Font.DISPLAY, TITLE, left, y + 4, ArfPlate.TITLE, TutorialPaint.Align.LEFT);
            ArfKit.text(g, caption, ArfKit.Font.TEXT, ArfKit.CAPTION, left, y + 17, ArfPlate.SOFT, TutorialPaint.Align.LEFT);
            float top = y + HEAD;
            for (Row row : rows) {
                TutorialPaint.item(g, row.item(), ArfKit.pixel(left) + icon / 2, ArfKit.pixel(top + (rowHeight - icon) / 2) + icon / 2, icon);
                ArfKit.centredText(g, row.name(), ArfKit.Font.TEXT, ArfKit.CAPTION, left + icon + 4, top, rowHeight, ArfPlate.TEXT, TutorialPaint.Align.LEFT);
                ArfKit.centredText(g, row.count(), ArfKit.Font.TEXT_STRONG, ArfKit.CAPTION, x + width - PAD, top, rowHeight, row.isEnough() ? ArfPlate.EDGE_DONE : ArfPlate.LACKING,
                        TutorialPaint.Align.RIGHT);
                top += rowHeight;
            }
            if (more != null) {
                ArfKit.centredText(g, more, ArfKit.Font.TEXT, ArfKit.CAPTION, left, top, rowHeight, ArfPlate.SOFT, TutorialPaint.Align.LEFT);
            }
        }
    }
}
