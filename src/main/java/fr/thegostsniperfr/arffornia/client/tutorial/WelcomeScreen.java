package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.screen.title.TitlePainter;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.minecraft.client.Minecraft;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Supplier;

/**
 * The welcome card of spec 023, once on first join over the spawn view: the tour, the rules on one page, joining a
 * friend, or building. {@code Esc} closes it without choosing: a tip says the tutorial key and {@code /tutorial} bring the
 * choices back (the menu's Start tab), and the Tutorial chip stays until the player starts a tutorial or closes it.
 */
public class WelcomeScreen extends Screen {
    /** One path of the card; {@code choice} is what the server records. */
    public record Path(String choice, Supplier<ItemStack> icon, String key, boolean recommended, Runnable then) {
    }

    static final List<Path> PATHS = List.of(
            new Path("tour", () -> new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), "tour", true, () -> Minecraft.getInstance().setScreen(null)),
            new Path("rules", () -> new ItemStack(Items.TARGET), "rules", false,
                    () -> Minecraft.getInstance().setScreen(new TutorialMenuScreen(null, "rules"))),
            new Path("friend", () -> new ItemStack(Items.PLAYER_HEAD), "friend", false,
                    () -> Minecraft.getInstance().setScreen(new FriendScreen())),
            new Path("build", () -> new ItemStack(Items.BRICKS), "build", false, () -> {
                Minecraft.getInstance().setScreen(null);
                TutorialGuide.open("getting-started/building.md");
            }));

    static final int TILE_H = 132;
    private static final int GAP = 6;

    private final long openedAt = Util.getMillis();
    private boolean chosen;
    private int hovered = -1;

    public WelcomeScreen() {
        super(Component.translatable("gui.arffornia.tutorial.welcome.title"));
    }

    private int panelW() {
        return Math.min(width - 24, 96 * PATHS.size() + GAP * (PATHS.size() - 1) + 28);
    }

    private int panelH() {
        return 78 + TILE_H + 30;
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private int top() {
        return Math.max(8, (height - panelH()) / 2);
    }

    private int[] tile(int i) {
        int inner = panelW() - 28;
        int w = (inner - GAP * (PATHS.size() - 1)) / PATHS.size();
        return new int[] {left() + 14 + i * (w + GAP), top() + 78, w, TILE_H};
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        float t = (Util.getMillis() - openedAt) / 1000f;
        float appear = TutorialPaint.easeOut(t / 0.45f);
        int left = left();
        int top = top();
        int right = left + panelW();
        int bottom = top + panelH();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, (1 - appear) * 14, 0);
        TitlePainter.disc(g, width / 2f, top + 30, panelW() * 0.6f, TitlePainter.alpha(0.22f * appear, 0xff7300), TitlePainter.alpha(0, 0xff7300));
        TutorialPaint.panel(g, left, top, right, bottom);

        TutorialPaint.text(g, Component.translatable("gui.arffornia.tutorial.welcome.eyebrow"), "label", 7.5f, width / 2f, top + 12,
                TutorialPaint.PEACH, TutorialPaint.Align.CENTER);
        TutorialPaint.text(g, title, "display", 17, width / 2f, top + 24, TutorialPaint.INK, TutorialPaint.Align.CENTER);
        Component safe = Component.translatable("gui.arffornia.tutorial.welcome.safe");
        float safeW = TutorialPaint.width(safe, "body", 8) + 14;
        TitlePainter.roundedBar(g, width / 2f - safeW / 2 - 4, top + 50, safeW + 8, 13, 0xFF15302E);
        TitlePainter.disc(g, width / 2f - safeW / 2 + 5, top + 56.5f, 3, TutorialPaint.TEAL, TutorialPaint.TEAL);
        TutorialPaint.text(g, safe, "body", 8, width / 2f - safeW / 2 + 12, top + 53, 0xFFB8F2EC, TutorialPaint.Align.LEFT);

        hovered = -1;
        for (int i = 0; i < PATHS.size(); i++) {
            int[] r = tile(i);
            float tileAppear = TutorialPaint.easeOut((t - 0.12f - i * 0.07f) / 0.4f);
            boolean hover = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            if (hover) {
                hovered = i;
            }
            pose.pushPose();
            pose.translate(0, (1 - tileAppear) * 10 - (hover ? 2 : 0), 0);
            drawTile(g, PATHS.get(i), r, hover, tileAppear, t);
            pose.popPose();
        }

        Component esc = Component.translatable("gui.arffornia.tutorial.welcome.later", KeyText.key(TutorialKeys.MENU.getName()));
        float escW = TutorialPaint.width(esc, "body", 7.5f);
        float capW = TutorialPaint.width(Component.translatable("gui.arffornia.tutorial.welcome.esc"), "label", 6.5f) + 6;
        float x = width / 2f - (escW + capW + 5) / 2;
        TutorialPaint.keyCap(g, Component.translatable("gui.arffornia.tutorial.welcome.esc"), 6.5f, x, bottom - 18, TutorialPaint.Align.LEFT);
        TutorialPaint.text(g, esc, "body", 7.5f, x + capW + 5, bottom - 18.5f, TutorialPaint.FAINT, TutorialPaint.Align.LEFT);
        pose.popPose();
    }

    static void drawTile(GuiGraphics g, Path path, int[] r, boolean hover, float appear, float t) {
        int x = r[0];
        int y = r[1];
        int w = r[2];
        int h = r[3];
        boolean lit = hover || path.recommended();
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, hover ? TutorialPaint.HOT : path.recommended() ? 0xFF9A3C00 : TutorialPaint.RIM);
        if (hover) {
            g.fillGradient(x, y, x + w, y + h, 0xFF4A2414, 0xFF26151A);
        } else {
            g.fillGradient(x, y, x + w, y + h, TutorialPaint.CARD, TutorialPaint.CARD_DIM);
        }
        if (path.recommended()) {
            Component ribbon = Component.translatable("gui.arffornia.tutorial.welcome.recommended");
            float rw = TutorialPaint.width(ribbon, "label", 6) + 8;
            g.fill(x + w - (int) rw, y, x + w, y + 10, TutorialPaint.HOT);
            TutorialPaint.text(g, ribbon, "label", 6, x + w - rw / 2, y + 2.2f, 0xFF1A0900, TutorialPaint.Align.CENTER);
        }
        float cx = x + w / 2f;
        float glow = hover ? 1 : path.recommended() ? 0.45f + 0.25f * (float) Math.sin(t * 2.4) : 0;
        TutorialPaint.hexPlate(g, cx, y + 30, 40, lit, glow);
        TutorialPaint.item(g, path.icon().get(), cx, y + 30, hover ? 26 : 24);

        String base = "gui.arffornia.tutorial.welcome." + path.key();
        Component name = Component.translatable(base);
        float size = Math.max(7.5f, Math.min(10, 10 * (w - 10) / TutorialPaint.width(name, "ui", 10)));
        TutorialPaint.text(g, name, "ui", size, cx, y + 58 + (10 - size) / 2, TutorialPaint.INK, TutorialPaint.Align.CENTER);
        List<FormattedText> lines = TutorialPaint.wrap(Component.translatable(base + ".line"), "body", 7.5f, w - 12, 4);
        TutorialPaint.lines(g, lines, 7.5f, 9, cx, y + 72, hover ? TutorialPaint.SOFT : TutorialPaint.MUTED, TutorialPaint.Align.CENTER);
        Component time = Component.translatable(base + ".time");
        float tw = TutorialPaint.width(time, "label", 6.5f) + 10;
        TitlePainter.roundedBar(g, cx - tw / 2, y + h - 16, tw, 10, hover ? 0xFFFF8C2E : 0xFF3A2C3E);
        TutorialPaint.text(g, time, "label", 6.5f, cx, y + h - 14, hover ? 0xFF1A0900 : TutorialPaint.PEACH, TutorialPaint.Align.CENTER);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && hovered >= 0) {
            choose(PATHS.get(hovered));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int index = keyCode - GLFW.GLFW_KEY_1;
        if (index >= 0 && index < PATHS.size()) {
            choose(PATHS.get(index));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void choose(Path path) {
        chosen = true;
        choose(minecraft, path);
    }

    static void choose(Minecraft mc, Path path) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        TutorialClient.request(Request.WELCOME, path.choice());
        path.then().run();
    }

    @Override
    public void removed() {
        if (!chosen) {
            TutorialClient.request(Request.WELCOME, "closed");
            minecraft.getToasts().addToast(new TipToast(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()),
                    Component.translatable("gui.arffornia.tutorial.welcome.closed_tip", KeyText.key(TutorialKeys.MENU.getName())), false));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
