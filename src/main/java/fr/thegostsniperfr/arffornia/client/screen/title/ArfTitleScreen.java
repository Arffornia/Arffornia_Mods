package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.client.screen.title.TitlePen.Align;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleLayout.Bar;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleLayout.Tile;
import fr.thegostsniperfr.arffornia.config.ApiConfig;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.lwjgl.glfw.GLFW;

/**
 * Arffornia's title screen (spec 007): seven block plates with a small stage each, over one of four places that take turns,
 * the wordmark, the server's MOTD of the day as vanilla's splash and keyboard navigation. The places and stages are
 * pictures baked by Arffornia_Assets {@code concepts/game-menu-2}; the layout is {@link TitleLayout}'s. The orange plate is
 * the one Enter presses. With vanilla's panorama speed at 0 (accessibility options) nothing moves.
 */
public class ArfTitleScreen extends Screen {
    static final String TEST_CLOCK = "arffornia.screens.testClock";
    private static final float SLIDE_SECONDS = 20, FADE_SECONDS = 0.9f;
    private static final int INK = TitleScenery.INK, MUTED = TitleScenery.MUTED, ORANGE = TitleScenery.ORANGE, AMBER = TitleScenery.AMBER,
            DARK = 0xff1a0900, GOLD = 0xffffcf7a, TEAL = 0xff35dccb, COPPER = 0xffffb969, TEXT_SHADOW = 0xb3080409;
    private static final int[] KEY = TitleScenery.KEY, LIT = TitleScenery.LIT;

    /** When the loading window showed its first picture, 0 without that window. */
    private static final long LOADING_START = Long.getLong(TitleScenery.CLOCK_START, 0);

    private final long openedAt = Util.getMillis();
    private final int splashRoll = System.getProperty(TEST_CLOCK) == null ? java.util.concurrent.ThreadLocalRandom.current().nextInt(1 << 16) : 0;
    private final MotdStore motdStore = new MotdStore(FMLPaths.GAMEDIR.get());
    private final NewsStore newsStore = new NewsStore(FMLPaths.GAMEDIR.get());
    private final Map<String, String> cachedMotd = new HashMap<>();
    private final Map<String, Float> hover = new HashMap<>();
    private final float[] slide = new float[2];
    private final SplashPicture splashPicture = new SplashPicture();
    @Nullable private Map<String, String> splashMotd;
    private TitleStatus status;
    private TitleLayout layout;
    private Bar bar;
    private String current = "play";
    private boolean byKeyboard;
    private boolean cursorHidden;
    /** The first frame drawn, and whether it was behind the fading loading window. */
    private long shownAt;
    private boolean afterLoading;
    private long pressedAt = -10_000, lastFrame, placeSince, placeFadeAt = -10_000;
    private ClientConfig.TitlePlace place = ClientConfig.TITLE_PLACE.get();
    @Nullable private ClientConfig.TitlePlace leaving;
    private double lastMouseX = Double.NaN, lastMouseY = Double.NaN;
    private float splashLeft;

    public ArfTitleScreen() {
        super(Component.translatable("gui.arffornia.title.narration"));
        for (String language : MotdText.LANGUAGES) {
            motdStore.read(language).ifPresent(line -> cachedMotd.put(language, line));
        }
        placeSince = clock();
    }

    /** Milliseconds for animations; frozen at open + {@value #TEST_CLOCK} ms for screen tests. */
    private long clock() {
        String frozen = System.getProperty(TEST_CLOCK);
        return frozen == null ? Util.getMillis() : openedAt + Long.parseLong(frozen);
    }

    /** Vanilla's own switch for a title background that does not move. */
    private boolean still() {
        return minecraft.options.panoramaSpeed().get() == 0;
    }

    private boolean instant() {
        return still() || System.getProperty(TEST_CLOCK) != null;
    }

    private boolean slideshow() {
        return ClientConfig.TITLE_SLIDESHOW.get() && !still();
    }

    /** Fixes what the screen tests look at. */
    void show(@Nullable ClientConfig.TitlePlace shownPlace, @Nullable String selected, boolean keyboard, @Nullable TitleStatus.Server state,
            @Nullable ArfforniaApiDtos.ProgressionState progression) {
        if (shownPlace != null) place = shownPlace;
        if (selected != null) current = selected;
        byKeyboard = keyboard;
        status.pretend(state, progression);
    }

    @Override
    protected void init() {
        if (status == null) status = new TitleStatus(minecraft, motdStore, newsStore);
        layout = TitleLayout.of(minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
        bar = null;
        // The loading window stays a second longer: long enough to have the place ready when it fades.
        TitleTextures.prepare(file(place));
        if (minecraft.getOverlay() != null && System.getProperty(TitleScenery.MENU_READY) == null) {
            System.setProperty(TitleScenery.MENU_READY, Long.toString(System.nanoTime()));
        }
    }

    @Override
    public void tick() {
        status.tick();
    }

    @Override
    public void removed() {
        status.close();
        splashPicture.close();
        showCursor();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- input

    private double design(double mouse) {
        return mouse * minecraft.getWindow().getGuiScale() / layout.k();
    }

    private Optional<String> at(double mouseX, double mouseY) {
        double x = design(mouseX), y = design(mouseY);
        Optional<String> onBar = bar == null ? Optional.empty() : bar.at(x, y);
        return onBar.isPresent() ? onBar : layout.tileAt(x, y).map(Tile::id);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (mouseX != lastMouseX || mouseY != lastMouseY) {
            if (!Double.isNaN(lastMouseX)) showCursor();
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            if (!cursorHidden) {
                byKeyboard = false;
                current = at(mouseX, mouseY).orElse("play");
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            Optional<String> hit = at(mouseX, mouseY);
            if (hit.isPresent()) {
                byKeyboard = false;
                current = hit.get();
                activate(current);
                return true;
            }
            if (design(mouseY) > layout.height() - 34 && design(mouseX) > layout.width() - 400) {
                minecraft.setScreen(new CreditsAndAttributionScreen(this));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        TitleNavigation.Arrow arrow = switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> TitleNavigation.Arrow.UP;
            case GLFW.GLFW_KEY_DOWN -> TitleNavigation.Arrow.DOWN;
            case GLFW.GLFW_KEY_LEFT -> TitleNavigation.Arrow.LEFT;
            case GLFW.GLFW_KEY_RIGHT -> TitleNavigation.Arrow.RIGHT;
            default -> null;
        };
        if (arrow != null) {
            takeKeyboard();
            current = TitleNavigation.move(layout.tiles().stream().map(t -> new TitleNavigation.Node(t.id(), t.x(), t.y())).toList(), !still(), current, arrow);
            minecraft.getNarrator().sayNow(Component.translatable("gui.arffornia.title.narrate", label(current), String.join(" ", help(current))));
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            takeKeyboard();
            activate(current);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void takeKeyboard() {
        byKeyboard = true;
        if (!cursorHidden) {
            cursorHidden = true;
            GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
        }
    }

    private void showCursor() {
        if (cursorHidden) {
            cursorHidden = false;
            GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        }
    }

    private void activate(String id) {
        pressedAt = clock();
        switch (id) {
            case "play" -> {
                ServerData server = status.server();
                if (server == null) {
                    minecraft.setScreen(new JoinMultiplayerScreen(this));
                } else {
                    ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(server.ip), server, false, null);
                }
            }
            case "single" -> minecraft.setScreen(new SelectWorldScreen(this));
            case "mile" -> ConfirmLinkScreen.confirmLinkNow(this, websiteRoot() + "/progression/" + minecraft.getUser().getName());
            case "mods" -> minecraft.setScreen(new ModListScreen(this));
            case "options" -> minecraft.setScreen(new OptionsScreen(this, minecraft.options));
            case "quit" -> minecraft.stop();
            case "news" -> {
                ArfforniaApiDtos.NewsHeadline headline = status.news();
                if (headline != null) {
                    ClientConfig.TITLE_NEWS_SEEN.set(headline.id());
                    ClientConfig.SPEC.save();
                }
                ConfirmLinkScreen.confirmLinkNow(this, headline != null ? headline.url() : websiteRoot() + "/news");
            }
            case "prev", "next" -> {
                changePlace(id.equals("next") ? 1 : -1);
                ClientConfig.TITLE_PLACE.set(place);
                ClientConfig.SPEC.save();
            }
            case "auto" -> {
                ClientConfig.TITLE_SLIDESHOW.set(!ClientConfig.TITLE_SLIDESHOW.get());
                ClientConfig.TITLE_PLACE.set(place);
                ClientConfig.SPEC.save();
                placeSince = clock();
            }
            default -> {}
        }
    }

    private void changePlace(int step) {
        if (leaving != null) TitleTextures.release(file(leaving));
        leaving = place;
        place = neighbour(step);
        placeFadeAt = placeSince = clock();
    }

    private ClientConfig.TitlePlace neighbour(int step) {
        ClientConfig.TitlePlace[] all = ClientConfig.TitlePlace.values();
        return all[Math.floorMod(place.ordinal() + step, all.length)];
    }

    private static String file(ClientConfig.TitlePlace place) {
        return place.name().toLowerCase(Locale.ROOT);
    }

    /** The website serves the API under /api: its pages are the same origin without it. */
    static String websiteRoot() {
        String api = ApiConfig.API_BASE_URL.get().replaceAll("/+$", "");
        return api.endsWith("/api") ? api.substring(0, api.length() - 4) : api;
    }

    // ---------------------------------------------------------------- render

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = clock();
        float dt = lastFrame == 0 ? 0 : TitleScenery.clamp((now - lastFrame) / 1000f, 0, 0.05f);
        lastFrame = now;
        if (shownAt == 0) {
            shownAt = now;
            afterLoading = minecraft.getOverlay() != null;
        }
        float t = ambient(now), opened = (now - shownAt) / 1000f;
        // NeoForge's loading overlay fades this screen out together with itself: the menu would come in through black.
        RenderSystem.setShaderColor(1, 1, 1, 1);
        TitleTextures.newFrame(afterLoading && minecraft.getOverlay() != null);
        SplashLayout splash = prepareSplash(g);

        TitleCanvas c = new TitleCanvas(g, layout.k());
        float slideWidth = still() ? 0 : c.width(tr("gui.arffornia.title.place.slideshow"), TitleCanvas.BODY, 19, layout.atLeast(11)) + (layout.small() ? 76 : 62);
        bar = layout.bar(widestPlaceName(c) + 32, slideWidth);
        ease(dt);
        TitleScenery.night(c, layout);
        drawPlaces(c, now, t);
        TitleScenery.veil(c, layout, t);
        drawMenu(c, now, t, opened);
        TitleScenery.column(c, () -> {
            drawBrand(c, splash, t, opened);
            drawInfo(c);
        });
        drawBar(c, now);
        drawFooter(c);
        c.finish();
    }

    /** Seconds of what moves by itself, carried on from the loading window: nothing jumps when this screen takes its place. */
    private float ambient(long now) {
        if (still()) return TitleScenery.STILL_AT;
        if (LOADING_START != 0 && System.getProperty(TEST_CLOCK) == null) return (System.nanoTime() - LOADING_START) / 1e9f;
        return (now - openedAt) / 1000f;
    }

    private void ease(float dt) {
        List<String> ids = new ArrayList<>(TitleNavigation.SWITCH);
        layout.tiles().forEach(tile -> ids.add(tile.id()));
        for (String id : ids) {
            float goal = id.equals(current) ? 1 : 0;
            hover.merge(id, goal, (was, to) -> instant() ? to : was + (to - was) * (1 - (float) Math.exp(-dt * 16)));
        }
        float[] goal = { 0, 0 };
        Optional<Tile> aimed = layout.tiles().stream().filter(tile -> tile.id().equals(current)).findFirst();
        if (!still() && !byKeyboard && !Double.isNaN(lastMouseX)) {
            goal[0] = (float) (lastMouseX / width * 2 - 1);
            goal[1] = (float) (lastMouseY / height * 2 - 1);
        } else if (!still() && aimed.isPresent()) {
            goal[0] = (aimed.get().x() - layout.menuX()) / 400;
            goal[1] = (aimed.get().y() - layout.menuY()) / 400;
        }
        for (int i = 0; i < 2; i++) slide[i] = instant() ? goal[i] : slide[i] + (goal[i] - slide[i]) * (1 - (float) Math.exp(-dt * 3));
    }

    private void drawPlaces(TitleCanvas c, long now, float t) {
        float shown = (now - placeSince) / 1000f;
        if (slideshow() && System.getProperty(TEST_CLOCK) == null) {
            if (shown > SLIDE_SECONDS - 2) TitleTextures.id(file(neighbour(1)) + ".jpg");
            if (shown > SLIDE_SECONDS) changePlace(1);
        }
        int back = TitleTextures.id(file(place) + ".jpg");
        if (back == 0) {
            // The clock of the fade starts with the picture, not with the click.
            placeFadeAt = now;
        }
        float fade = (instant() || afterLoading && leaving == null) && back != 0 ? 1 : TitleScenery.clamp((now - placeFadeAt) / 1000f / FADE_SECONDS, 0, 1);
        if (leaving != null && fade < 1) drawPlace(c, leaving, t, 1);
        if (leaving != null && fade >= 1) {
            TitleTextures.release(file(leaving));
            leaving = null;
        }
        drawPlace(c, place, t, fade * fade * (3 - 2 * fade));
    }

    private void drawPlace(TitleCanvas c, ClientConfig.TitlePlace which, float t, float alpha) {
        String name = file(which);
        TitleScenery.place(c, layout, name, TitleTextures.art().places().get(name), TitleTextures::id, slide[0], slide[1], still(), t, alpha);
    }

    // ---------------------------------------------------------------- tiles

    private void drawMenu(TitleCanvas c, long now, float t, float opened) {
        List<Tile> tiles = layout.tiles();
        float u = layout.unit();
        for (Tile tile : tiles) {
            if (arrival(tiles.indexOf(tile), opened) > 0) plate(c, size(tile) + "_shadow", tile.x() - tile.w() / 2, tile.y() - tile.h() / 2 + 8 * u);
        }
        List<Tile> order = new ArrayList<>(tiles);
        order.sort(Comparator.<Tile, Boolean>comparing(tile -> tile.id().equals(current)).thenComparing(Tile::y));
        for (Tile tile : order) {
            float arrival = arrival(tiles.indexOf(tile), opened);
            if (arrival > 0) drawTile(c, tile, now, t, arrival);
        }
    }

    private float arrival(int index, float opened) {
        return instant() ? 1 : TitleScenery.clamp((opened - 0.15f - index * 0.055f) / 0.32f, 0, 1);
    }

    private void drawTile(TitleCanvas c, Tile tile, long now, float t, float arrival) {
        boolean on = tile.id().equals(current), play = tile.play(), off = play && status.serverState() == TitleStatus.Server.OFFLINE, lit = on && !off;
        String style = size(tile) + '_' + (off ? on ? "offLit" : "off" : on ? "lit" : play ? "calm" : "dark");
        float u = layout.unit(), v = u / 4, hovered = hover.getOrDefault(tile.id(), 0f), pressed = on ? 1 - TitleScenery.clamp((now - pressedAt) / 160f, 0, 1) : 0;
        // Plates move by whole plate pixels.
        int rise = Math.round(2 * hovered * (1 - pressed) - 3 * pressed - (1 - overshoot(arrival)) * 12);
        float left = tile.x() - tile.w() / 2, y = tile.y() - rise * u, top = y - tile.h() / 2;
        if (on && byKeyboard) plate(c, size(tile) + "_ring", left - TitleLayout.RING * u, top - TitleLayout.RING * u);
        for (int i = TitleLayout.DEPTH + rise; i > 0; i--) plate(c, style + "_side", left, top + i * u);
        plate(c, style, left, top);
        drawStage(c, tile, y, hovered, !off && (play || on) ? t : 0, off ? 0.55f : 1);
        plate(c, style + "_lip", left, top);

        if (play) {
            String label = label("play").toUpperCase(Locale.ROOT);
            float size = (off ? 30 : 43) * v, tracking = 0.12f, sign = off ? 0 : 28 * v, w = c.trackedWidth(label, TitleCanvas.ACTION, size, 0, tracking);
            float labelY = y + (layout.small() ? 94 : 85) * v, signX = tile.x() - (w + sign) / 2 + 8 * v, r = 12 * v;
            int colour = off ? INK : lit ? DARK : COPPER;
            if (!off) c.poly(colour, signX - r * 0.55f, labelY - r, signX + r, labelY, signX - r * 0.55f, labelY + r);
            c.text(label, TitleCanvas.ACTION, size, 0, tile.x() + sign / 2, labelY, colour, Align.CENTER, tracking, 0);
            if (!layout.small()) {
                String line = fit(c, subtitle("play"), TitleCanvas.STRONG, 17 * v, 226 * v);
                c.text(line, TitleCanvas.STRONG, 17 * v, 0, tile.x(), y + 113 * v, off ? GOLD : lit ? 0xff3a1500 : 0xfff0d3bd, Align.CENTER);
            }
            return;
        }
        String line = layout.small() ? "" : subtitle(tile.id());
        c.text(label(tile.id()), TitleCanvas.DISPLAY, 25 * v, layout.atLeast(layout.texel() == 1 ? 10 : 12), tile.x(), y + (line.isEmpty() ? 79 : 70) * v, lit ? DARK : INK, Align.CENTER);
        String family = lit ? TitleCanvas.STRONG : TitleCanvas.BODY;
        c.text(fit(c, line, family, 17.5f * v, 180 * v), family, 17.5f * v, 0, tile.x(), y + 92 * v, lit ? 0xff3a1500 : 0xffeadfe7, Align.CENTER);
        ArfforniaApiDtos.NewsHeadline headline = status.news();
        if (tile.id().equals("news") && layout.k() >= 0.4f && headline != null && headline.id() != ClientConfig.TITLE_NEWS_SEEN.get()) {
            String chip = tr("gui.arffornia.title.news.new");
            float w = c.trackedWidth(chip, TitleCanvas.DISPLAY, 15, layout.atLeast(10), 0.05f) + 22, h = layout.small() ? 34 : 26, x = tile.x() - 62 * v, chipY = top + 10 * v;
            TitleScenery.block(c, x - w / 2, chipY - h / 2, w, h, LIT);
            c.text(chip, TitleCanvas.DISPLAY, 15, layout.atLeast(10), x, chipY, DARK, Align.CENTER, 0.05f, 0);
        }
    }

    private static String size(Tile tile) {
        return tile.play() ? "big" : "small";
    }

    private void plate(TitleCanvas c, String name, float x, float y) {
        int[] r = TitleTextures.art().plates().get(name);
        float u = layout.unit(), k = layout.k(), sheet = 512;
        c.image(TitleTextures.id(TitleTextures.PLATES), Math.round(x * k) / k, Math.round(y * k) / k, r[2] * u, r[3] * u,
                r[0] / sheet, r[1] / sheet, (r[0] + r[2]) / sheet, (r[1] + r[3]) / sheet, 1);
    }

    /** The small stage stands on the plate, its base as wide as the recess. */
    private void drawStage(TitleCanvas c, Tile tile, float y, float hovered, float t, float alpha) {
        String name = tile.id().equals("single") ? "solo" : tile.id();
        TitleArt.Stage s = TitleTextures.art().stages().get(name);
        float f = tile.w() / 326, z = 274 * f / (7.071f * s.k()) * (1 + 0.04f * hovered), left = tile.x() - s.cx() * z, top = y - 3 * f - s.cy() * z;
        c.image(TitleTextures.id("stage_" + name + ".png"), left + s.x() * z, top + s.y() * z, s.w() * z, s.h() * z, alpha);
        if (s.anim() != null) TitleScenery.strip(c, TitleTextures.id("stage_" + name + "_anim.png"), s.anim(), left, top, z, t, alpha);
    }

    private static String fit(TitleCanvas c, String text, String family, float size, float room) {
        return text.isEmpty() ? text : TextWrap.wrap(text, s -> c.width(s, family, size, 0), room, 1).getFirst();
    }

    // ---------------------------------------------------------------- what the tiles say

    private String label(String id) {
        return switch (id) {
            case "play" -> tr(status.serverState() == TitleStatus.Server.OFFLINE ? "gui.arffornia.title.play.offline" : "gui.arffornia.title.play");
            case "single" -> tr("gui.arffornia.title.solo");
            case "mile" -> tr("gui.arffornia.title.milestones");
            case "mods" -> tr("fml.menu.mods");
            case "options" -> tr("gui.arffornia.title.options");
            case "quit" -> tr("gui.arffornia.title.quit");
            case "news" -> tr("gui.arffornia.title.news");
            default -> tr("gui.arffornia.title.place");
        };
    }

    private String subtitle(String id) {
        boolean offline = status.serverState() == TitleStatus.Server.OFFLINE;
        return switch (id) {
            case "play" -> switch (status.serverState()) {
                case ONLINE -> firstVisit() ? tr("gui.arffornia.title.play.guided") : tr("gui.arffornia.title.play.online", status.onlinePlayers());
                case CHECKING -> tr("gui.arffornia.title.server.checking");
                case OFFLINE -> tr("gui.arffornia.title.play.retry", status.retrySeconds());
                case NONE -> tr("gui.arffornia.title.play.choose");
            };
            case "single" -> offline ? tr("gui.arffornia.title.solo.offline") : status.lastWorld().orElse(tr("gui.arffornia.title.solo.new"));
            case "mile" -> {
                ArfforniaApiDtos.ProgressionState p = status.progression();
                yield p == null ? "" : StageProgress.of(p).map(s -> tr("gui.arffornia.title.milestones.stage", s.done(), s.required()))
                        .orElse(tr("gui.arffornia.title.milestones.done", p.completed().size()));
            }
            case "mods" -> tr("gui.arffornia.title.mods.loaded", ModList.get().size());
            case "news" -> tr("gui.arffornia.title.news.open");
            default -> "";
        };
    }

    private boolean firstVisit() {
        ArfforniaApiDtos.ProgressionState p = status.progression();
        return p != null && p.completed().isEmpty();
    }

    /** False too when the website does not answer: then the screen says neither "your base" nor "first visit". */
    private boolean hasPlayed() {
        ArfforniaApiDtos.ProgressionState p = status.progression();
        return p != null && !p.completed().isEmpty();
    }

    /** What the selected tile does, one entry a paragraph. */
    private List<String> help(String id) {
        return switch (id) {
            case "play" -> switch (status.serverState()) {
                case ONLINE -> Stream.of(switch (status.onlinePlayers()) {
                    case 0 -> tr("gui.arffornia.title.help.play.nobody");
                    case 1 -> tr("gui.arffornia.title.help.play.one");
                    default -> tr("gui.arffornia.title.help.play.many", status.onlinePlayers());
                }, hasPlayed() ? tr("gui.arffornia.title.help.play.base") : firstVisit() ? tr("gui.arffornia.title.help.play.first") : "").filter(said -> !said.isEmpty()).toList();
                case CHECKING -> List.of(tr("gui.arffornia.title.help.play.checking"));
                case OFFLINE -> List.of(tr("gui.arffornia.title.help.play.offline"), tr("gui.arffornia.title.help.play.solo"));
                case NONE -> List.of(tr("gui.arffornia.title.help.play.choose"));
            };
            case "single" -> List.of(tr("gui.arffornia.title.help.solo"),
                    status.lastWorld().map(w -> tr("gui.arffornia.title.help.solo.last", w)).orElse(tr("gui.arffornia.title.help.solo.new")));
            case "mile" -> {
                ArfforniaApiDtos.ProgressionState p = status.progression();
                Optional<StageProgress> stage = p == null ? Optional.empty() : StageProgress.of(p);
                yield List.of(stage.map(s -> tr("gui.arffornia.title.help.milestones.stage", s.done(), s.required(), s.stage()))
                        .orElse(tr("gui.arffornia.title.help.milestones")), tr("gui.arffornia.title.help.website"));
            }
            case "mods" -> List.of(tr("gui.arffornia.title.help.mods", ModList.get().size()), tr("gui.arffornia.title.help.mods.list"));
            case "options" -> List.of(tr("gui.arffornia.title.help.options"));
            case "quit" -> List.of(tr("gui.arffornia.title.help.quit"), tr("gui.arffornia.title.help.quit.bye"));
            case "news" -> {
                ArfforniaApiDtos.NewsHeadline headline = status.news();
                yield List.of(headline == null ? tr("gui.arffornia.title.help.news") : headline.title(), tr("gui.arffornia.title.help.website"));
            }
            case "auto" -> slideshow() ? List.of(tr("gui.arffornia.title.help.slideshow.on"), tr("gui.arffornia.title.help.slideshow.keep"))
                    : List.of(tr("gui.arffornia.title.help.slideshow.off"), tr("gui.arffornia.title.help.slideshow.start"));
            default -> List.of(tr("gui.arffornia.title.help.place"), tr("gui.arffornia.title.help.place.count"));
        };
    }

    // ---------------------------------------------------------------- left column

    private String splash() {
        if (splashMotd == null) splashMotd = SplashSource.decide(status.serverState(), status.motd(), cachedMotd);
        if (splashMotd == null || minecraft.options.hideSplashTexts().get()) return "";
        Language language = Language.getInstance();
        if (!splashMotd.isEmpty()) return SplashSource.lineFor(splashMotd, MotdText.language(language.getOrDefault(MotdText.PICK_KEY)));
        List<String> pool = SplashPool.lines(key -> language.has(key) ? language.getOrDefault(key) : null);
        return SplashPool.pick(pool, tr("gui.arffornia.title.tagline"), splashRoll);
    }

    @Nullable
    private SplashLayout prepareSplash(GuiGraphics g) {
        String text = splash();
        if (text.isEmpty()) return null;
        int measured = 48;
        SplashLayout splash = SplashLayout.of(text, s -> TitleCanvas.physicalWidth(s, TitleCanvas.DISPLAY, measured) / measured);
        splashPicture.prepare(g, splash.lines(), Math.max(8, Math.round(splash.size() * TitleLayout.COLUMN_SCALE * layout.k())));
        return splash;
    }

    private void drawBrand(TitleCanvas c, @Nullable SplashLayout splash, float t, float opened) {
        int[] word = TitleTextures.art().word();
        TitleScenery.brand(c, layout, tr("gui.arffornia.brand.eyebrow", TitleBrand.SEASON), word, TitleTextures::id);
        splashLeft = 0;
        if (splash == null) return;
        float cx = TitleScenery.splashX(word), cy = TitleScenery.splashY(splash);
        splashLeft = cx - splash.halfWidth();
        // The loading window already shows the line of the day.
        boolean there = instant() || afterLoading && LOADING_START != 0 && !cachedMotd.isEmpty();
        float alpha = there ? 1 : TitleScenery.clamp((opened - 0.9f) / 0.3f, 0, 1), pulse = still() ? 1 : SplashLayout.pulse(t);
        splashPicture.draw(c, c.x(cx), c.y(cy), pulse, alpha);
    }

    private void drawInfo(TitleCanvas c) {
        float x = TitleLayout.MARGIN, y = 292, size = 25, min = layout.atLeast(12);
        c.rect(x, y - 40, 64, 4, ORANGE);
        c.text(label(current), TitleCanvas.DISPLAY, 42, 0, x, y, INK, Align.LEFT, 0, TEXT_SHADOW);
        // In a tiny window the lines, held at a readable size, would run into the yellow line.
        if (layout.k() < 0.4f) return;
        float room = (splashLeft == 0 ? 700 : splashLeft) - x - 12, lineY = y + 48;
        for (String paragraph : help(current)) {
            for (String line : TextWrap.wrap(paragraph, s -> c.width(s, TitleCanvas.BODY, size, min), room, 2)) {
                c.text(line, TitleCanvas.BODY, size, min, x, lineY, INK, Align.LEFT, 0, TEXT_SHADOW);
                lineY += 34;
            }
        }
        float extra = lineY + 12;
        if (current.equals("play") && status.serverState() == TitleStatus.Server.OFFLINE) {
            c.text(tr("gui.arffornia.title.play.retryNow"), TitleCanvas.BODY, 23, min, x, extra, GOLD, Align.LEFT, 0, TEXT_SHADOW);
        }
        ArfforniaApiDtos.ProgressionState p = status.progression();
        if (current.equals("mile") && p != null) {
            StageProgress.of(p).filter(s -> s.required() > 0).ifPresent(s -> {
                int pips = Math.min(s.required(), 10), done = (int) (s.fraction() * pips);
                for (int i = 0; i < pips; i++) c.rect(x + i * 40, extra - 6, 32, 14, i < done ? AMBER : TitleScenery.night(0.75f));
            });
        }
    }

    // ---------------------------------------------------------------- bottom

    private float widestPlaceName(TitleCanvas c) {
        float widest = 0;
        for (ClientConfig.TitlePlace p : ClientConfig.TitlePlace.values()) widest = Math.max(widest, c.width(placeName(p), TitleCanvas.STRONG, 21, layout.atLeast(11)));
        return widest;
    }

    private static String placeName(ClientConfig.TitlePlace place) {
        return tr("gui.arffornia.title.place." + file(place));
    }

    private void drawBar(TitleCanvas c, long now) {
        TitleScenery.block(c, bar.x(), bar.y(), bar.width(), bar.h(), KEY);
        float middle = bar.y() + bar.h() / 2;
        for (String id : TitleNavigation.SWITCH) {
            float x = bar.left(id), w = bar.width(id), cx = x + bar.h() / 2;
            if (w == 0) continue;
            boolean on = id.equals(current);
            if (on) {
                TitleScenery.block(c, x, bar.y(), w, bar.h(), LIT);
                if (byKeyboard) frame(c, x - 5, bar.y() - 5, w + 10, bar.h() + 10);
            }
            int colour = on ? DARK : INK;
            if (!id.equals("auto")) {
                float s = id.equals("prev") ? -1 : 1;
                for (int v = -1; v <= 1; v += 2) c.poly(colour, cx + s * 6, middle, cx - s * 4, middle + v * 10, cx - s * 7, middle + v * 7, cx, middle);
                continue;
            }
            if (slideshow()) {
                c.rect(cx - 7, middle - 8, 5, 16, colour);
                c.rect(cx + 2, middle - 8, 5, 16, colour);
            } else {
                c.poly(colour, cx - 6, middle - 9, cx + 8, middle, cx - 6, middle + 9);
            }
            c.text(tr("gui.arffornia.title.place.slideshow"), TitleCanvas.BODY, 19, layout.atLeast(11), x + bar.h() - 2, middle, colour, Align.LEFT);
            if (slideshow()) c.rect(x, bar.y() + bar.h() - 4, w * TitleScenery.clamp((now - placeSince) / 1000f / SLIDE_SECONDS, 0, 1), 4, on ? DARK : ORANGE);
        }
        c.text(placeName(place), TitleCanvas.STRONG, 21, layout.atLeast(11), bar.x() + bar.h() + bar.nameWidth() / 2, middle, INK, Align.CENTER);
    }

    private static void frame(TitleCanvas c, float x, float y, float w, float h) {
        c.rect(x, y, w, 3, TEAL);
        c.rect(x, y + h - 3, w, 3, TEAL);
        c.rect(x, y, 3, h, TEAL);
        c.rect(x + w - 3, y, 3, h, TEAL);
    }

    private void drawFooter(TitleCanvas c) {
        float x = TitleLayout.MARGIN, right = layout.width() - 60, h = layout.height(), min = layout.atLeast(10);
        String version = ModList.get().getModContainerById(Arffornia.MODID).map(m -> m.getModInfo().getVersion().toString()).orElse("?");
        TitleScenery.disclaimer(c, layout, tr("gui.arffornia.title.disclaimer"));
        c.text(tr("gui.arffornia.title.version", version, FMLLoader.versionInfo().neoForgeVersion()), TitleCanvas.BODY, 17, min, x, h - 20, MUTED, Align.LEFT);
        c.text(tr("title.credits"), TitleCanvas.BODY, 17, min, right, h - 20, MUTED, Align.RIGHT);
        if (layout.small()) return;
        float y = h - 54, size = 18;
        String confirm = tr("gui.arffornia.title.keys.select"), move = tr("gui.arffornia.title.keys.move"), enter = tr("key.keyboard.enter");
        float at = right - c.width(confirm, TitleCanvas.BODY, size, 0);
        c.text(confirm, TitleCanvas.BODY, size, 0, at, y, INK, Align.LEFT);
        float cap = c.width(enter, TitleCanvas.STRONG, 17, 0) + 26;
        at -= cap + 10;
        TitleScenery.block(c, at, y - 17, cap, 34, KEY);
        c.text(enter, TitleCanvas.STRONG, 17, 0, at + cap / 2, y - 1, INK, Align.CENTER);
        at -= c.width(move, TitleCanvas.BODY, size, 0) + 24;
        c.text(move, TitleCanvas.BODY, size, 0, at, y, INK, Align.LEFT);
        at -= 170;
        int[][] arrows = { { -1, 0 }, { 0, -1 }, { 0, 1 }, { 1, 0 } };
        for (int[] d : arrows) {
            TitleScenery.block(c, at, y - 17, 34, 34, KEY);
            float cx = at + 17, cy = y - 1, r = 6;
            c.poly(INK, cx + d[0] * r, cy + d[1] * r, cx - d[0] * r * 0.7f - d[1] * r, cy - d[1] * r * 0.7f - d[0] * r,
                    cx - d[0] * r * 0.7f + d[1] * r, cy - d[1] * r * 0.7f + d[0] * r);
            at += 40;
        }
    }

    // ---------------------------------------------------------------- helpers

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static float overshoot(float x) {
        return 1 + 2.2f * (float) Math.pow(x - 1, 3) + 1.2f * (float) Math.pow(x - 1, 2);
    }
}
