package fr.thegostsniperfr.arffornia.client.launch;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialCamera;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint.Align;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket.Flight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.Optional;

/**
 * The small card of a launch: who, what, and which way to look. It waits while a menu is open, sits under the boss
 * bars, and slides in and out.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class LaunchCard {
    private static final int SHOWN_TICKS = 120;
    private static final int SLIDE_TICKS = 10;
    private static final int WELL = 26;
    private static final int PAD = 7;
    private static final int MAX_TEXT = 180;
    private static final int TOP = 6;

    private static ClientboundLiveLaunchPacket shown;
    private static int age;
    private static int bossBarsBottom;

    private LaunchCard() {
    }

    static void show(ClientboundLiveLaunchPacket packet) {
        shown = packet;
        age = 0;
    }

    static void tick(Minecraft mc) {
        if (shown == null || SkyLaunches.isPinned()) {
            return;
        }
        if (mc.level == null || age >= SHOWN_TICKS) {
            shown = null;
        } else if (mc.screen == null) {
            age++;
        }
    }

    /** GUI lint and dev screenshots: the card, fully in. */
    public static void showForTests(ClientboundLiveLaunchPacket packet) {
        shown = packet;
        age = SLIDE_TICKS;
    }

    public static void hide() {
        shown = null;
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        bossBarsBottom = event.getY() + event.getIncrement();
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (shown != null && mc.player != null && mc.screen == null && !mc.options.hideGui && !TutorialCamera.active()) {
            draw(event.getGuiGraphics(), mc, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        bossBarsBottom = 0;
    }

    private static void draw(GuiGraphics g, Minecraft mc, float partialTick) {
        Flight first = shown.flights().getFirst();
        int others = shown.flights().size() - 1 + shown.more();
        Component team = others == 0 ? first.team() : Component.translatable("gui.arffornia.launch.teams", first.team(), others);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        Optional<Vec3> direction = SkyLaunches.direction(first, eye);
        double turn = direction.map(to -> Mth.wrapDegrees(Math.toDegrees(Mth.atan2(-to.x, to.z)) - mc.gameRenderer.getMainCamera().getYRot())).orElse(0.0);
        Component where = Component.translatable(direction.isEmpty() ? "gui.arffornia.launch.elsewhere"
                : Math.abs(turn) < 35 ? "gui.arffornia.launch.ahead" : Math.abs(turn) > 135 ? "gui.arffornia.launch.behind"
                : turn < 0 ? "gui.arffornia.launch.left" : "gui.arffornia.launch.right");

        Component title = ArfKit.fit(team, ArfKit.Font.UI, ArfKit.BODY, MAX_TEXT);
        Component progress = ArfKit.fit(first.progress(), ArfKit.Font.BODY, ArfKit.CAPTION, MAX_TEXT);
        float text = Math.max(ArfKit.width(title, ArfKit.Font.UI, ArfKit.BODY),
                Math.max(ArfKit.width(progress, ArfKit.Font.BODY, ArfKit.CAPTION), ArfKit.width(where, ArfKit.Font.LABEL, ArfKit.CAPTION)));
        int textLeft = direction.isPresent() ? PAD + WELL + PAD : PAD + 2;
        int w = textLeft + Mth.ceil(text) + PAD + 2;
        int h = PAD * 2 + 32;
        float in = Math.min(1, Math.min(age + partialTick, SHOWN_TICKS - age - partialTick) / SLIDE_TICKS);
        in = Math.max(0, in) * (2 - Math.max(0, in));
        int x = (g.guiWidth() - w) / 2;
        int y = Math.round(Mth.lerp(in, -h, Math.max(TOP, bossBarsBottom + 2)));
        ArfKit.panel(g, x, y, w, h);
        if (direction.isPresent()) {
            int wellY = y + (h - WELL) / 2 + 1;
            ArfKit.well(g, x + PAD, wellY, WELL, WELL);
            arrow(g, x + PAD + WELL / 2F, wellY + WELL / 2F, Math.toRadians(turn));
        }
        ArfKit.text(g, title, ArfKit.Font.UI, ArfKit.BODY, x + textLeft, y + PAD + 1, ArfTokens.TEXT, Align.LEFT);
        ArfKit.text(g, progress, ArfKit.Font.BODY, ArfKit.CAPTION, x + textLeft, y + PAD + 13, ArfTokens.TEXT_MUTED, Align.LEFT);
        ArfKit.text(g, where, ArfKit.Font.LABEL, ArfKit.CAPTION, x + textLeft, y + PAD + 24, ArfTokens.SECOND_TEXT, Align.LEFT);
    }

    /** Up is straight ahead, right is to the right. */
    private static void arrow(GuiGraphics g, float cx, float cy, double turn) {
        float[] shape = {0, -8, 7, 6, 0, 2.5F, -7, 6};
        float[] turned = new float[shape.length];
        float c = (float) Math.cos(turn);
        float s = (float) Math.sin(turn);
        for (int i = 0; i < shape.length; i += 2) {
            turned[i] = cx + shape[i] * c - shape[i + 1] * s;
            turned[i + 1] = cy + shape[i] * s + shape[i + 1] * c;
        }
        ArfKit.polygon(g, ArfTokens.SECOND, turned);
    }
}
