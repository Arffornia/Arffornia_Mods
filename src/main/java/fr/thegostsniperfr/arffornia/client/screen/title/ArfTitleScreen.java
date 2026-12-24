package fr.thegostsniperfr.arffornia.client.screen.title;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.client.screen.title.TitleCanvas.Align;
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
    private static final float SLIDE_SECONDS = 20, FADE_SECONDS = 0.9f, STILL_AT = 7.3f;
    private static final int NIGHT = 0x0f0a10, INK = 0xfff2eaef, MUTED = 0xffd3c6d0, DARK = 0xff1a0900, GOLD = 0xffffcf7a, ORANGE = 0xffff7300, AMBER = 0xffff9a3c,
            TEAL = 0xff35dccb, COPPER = 0xffffb969, TEXT_SHADOW = 0xb3080409;
    /** Outline, face, light edge, dark edge of the small raised blocks. */
    private static final int[] KEY = { 0xff100a12, 0xff33273a, 0xff75637d, 0xff1f1722 }, LIT = { 0xff2a1002, 0xffff8a26, 0xffffd79a, 0xffb84f04 };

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
        float dt = lastFrame == 0 ? 0 : clamp((now - lastFrame) / 1000f, 0, 0.05f);
        lastFrame = now;
        float t = still() ? STILL_AT : (now - openedAt) / 1000f;
        TitleTextures.newFrame();
        SplashLayout splash = prepareSplash(g);

        TitleCanvas c = new TitleCanvas(g, layout.k());
        float slideWidth = still() ? 0 : c.width(tr("gui.arffornia.title.place.slideshow"), TitleCanvas.BODY, 19, small(11)) + (layout.small() ? 76 : 62);
        bar = layout.bar(widestPlaceName(c) + 32, slideWidth);
        ease(dt);
        c.rect(0, 0, layout.width(), layout.height(), 0xff000000 | NIGHT);
        drawPlaces(c, now, t);
        drawVeil(c, t);
        drawMenu(c, now, t);
        c.scaled(TitleLayout.MARGIN, TitleLayout.COLUMN_TOP, TitleLayout.COLUMN_SCALE, () -> {
            drawBrand(c, splash, t);
            drawInfo(c);
        });
        drawBar(c, now);
        drawFooter(c);
        c.finish();
    }

    private float small(float physicalPixels) {
        return layout.small() ? physicalPixels : 0;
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
        float fade = instant() && back != 0 ? 1 : clamp((now - placeFadeAt) / 1000f / FADE_SECONDS, 0, 1);
        if (leaving != null && fade < 1) drawPlace(c, leaving, t, 1);
        if (leaving != null && fade >= 1) {
            TitleTextures.release(file(leaving));
            leaving = null;
        }
        drawPlace(c, place, t, fade * fade * (3 - 2 * fade));
    }

    /** Two depths: the place slides a little with the pointer, the objects close to the viewer slide more. */
    private void drawPlace(TitleCanvas c, ClientConfig.TitlePlace which, float t, float alpha) {
        String name = file(which);
        TitleArt.Place p = TitleTextures.art().places().get(name);
        int back = TitleTextures.id(name + ".jpg");
        if (back == 0 || alpha <= 0) return;
        float w = layout.width() * layout.k(), h = layout.height() * layout.k(), scale = Math.max(h / p.h(), w / p.w()) * 1.035f, margin = 0.007f * p.w() * scale;
        float unit = p.w() / 2592f, sway = still() ? 0 : (float) Math.sin(t / 9);
        float left = clamp(w * (layout.width() > 2200 ? 0.47f : 0.275f) - p.focus() * p.w() * scale, w - p.w() * scale + margin, -margin), top = (h - p.h() * scale) / 2;
        float keepK = c.k, keepX = c.ox, keepY = c.oy;
        c.k = scale;
        c.ox = left - (slide[0] * 14 + sway * 4) * unit * scale;
        c.oy = top - slide[1] * 8 * unit * scale;
        c.image(back, 0, 0, p.w(), p.h(), alpha);
        for (int i = 0; i < p.regions().size(); i++) {
            strip(c, TitleTextures.id(name + "_" + i + ".jpg"), p.regions().get(i), 0, 0, 1, t, alpha);
        }
        drawSmoke(c, p, t, alpha);
        if (p.near() != null) {
            c.ox -= (slide[0] * 24 + sway * 5) * unit * scale;
            c.oy -= slide[1] * 12 * unit * scale;
            c.image(TitleTextures.id(name + "_near.png"), p.near().x(), p.near().y(), p.near().w(), p.near().h(), alpha);
        }
        c.k = keepK;
        c.ox = keepX;
        c.oy = keepY;
    }

    /** One frame of a moving part, a pixel in from its cell so that neighbours do not bleed in. */
    private static void strip(TitleCanvas c, int id, TitleArt.Strip s, float x, float y, float scale, float t, float alpha) {
        int frame = s.frame(t), column = frame % s.cols(), row = frame / s.cols();
        float w = s.w() * s.cols(), h = s.h() * s.rows(), u = column * s.w(), v = row * s.h();
        c.image(id, x + (s.x() + 1) * scale, y + (s.y() + 1) * scale, (s.w() - 2) * scale, (s.h() - 2) * scale,
                (u + 1) / w, (v + 1) / h, (u + s.w() - 1) / w, (v + s.h() - 1) / h, alpha);
    }

    private static void drawSmoke(TitleCanvas c, TitleArt.Place p, float t, float alpha) {
        for (int j = 0; j < p.smoke().size(); j++) {
            float[] s = p.smoke().get(j);
            for (int i = 0; i < 8; i++) {
                float v = (i + hash(i, j) * 0.6f) / 8 + t * 0.13f, q = v % 1, unit = s[2], size = unit * (0.1f + q * 0.26f) * (0.7f + 0.6f * hash(i, (int) v));
                float x = s[0] + (hash(i, (int) v + j) - 0.5f) * unit * 0.4f * (0.3f + q) + q * q * unit * 0.7f, y = s[1] - q * unit * 2.6f, e = size / 2;
                float a = 0.3f * alpha * clamp(q * 7, 0, 1) * (float) Math.pow(1 - q, 1.3), grey = 74 + 76 * q;
                c.poly(smoke(grey * 1.25f, a), x, y - e, x + size, y, x, y + e, x - size, y);
                c.poly(smoke(grey * 0.8f, a), x - size, y, x, y + e, x, y + e + size, x - size, y + size);
                c.poly(smoke(grey, a), x + size, y, x, y + e, x, y + e + size, x + size, y + size);
            }
        }
    }

    private static int smoke(float grey, float alpha) {
        int v = Math.min(255, Math.round(grey));
        return TitlePainter.alpha(alpha, v << 16 | Math.round(v * 0.95f) << 8 | v);
    }

    private void drawVeil(TitleCanvas c, float t) {
        float w = layout.width(), h = layout.height(), m = layout.menuX() - 440;
        c.gradient(0, 0, w, 420, night(0.76f), night(0), false);
        c.glow(0, 180, 860, NIGHT, 0.5f);
        c.glow(260, 350, 420, NIGHT, 0.5f);
        c.gradient(m - 260, 0, 420, h, night(0), night(0.36f), true);
        c.gradient(m + 160, 0, w - m - 160, h, night(0.36f), night(0.42f), true);
        c.gradient(0, h - 220, w, 220, night(0), night(0.9f), false);
        for (int i = 0; i < 26; i++) {
            float u = (hash(i, 1) + t * (0.008f + 0.01f * hash(i, 2))) % 1, size = hash(i, 4) > 0.7f ? 5 : 3;
            c.rect(hash(i, 3) * w + (float) Math.sin(t * 0.3 + i) * 26, (1 - u) * h, size, size, TitlePainter.alpha(0.34f * (float) Math.sin(u * Math.PI), 0xffd6a0));
        }
    }

    private static int night(float alpha) {
        return TitlePainter.alpha(alpha, NIGHT);
    }

    // ---------------------------------------------------------------- tiles

    private void drawMenu(TitleCanvas c, long now, float t) {
        List<Tile> tiles = layout.tiles();
        float u = layout.unit();
        for (Tile tile : tiles) plate(c, size(tile) + "_shadow", tile.x() - tile.w() / 2, tile.y() - tile.h() / 2 + 8 * u);
        List<Tile> order = new ArrayList<>(tiles);
        order.sort(Comparator.<Tile, Boolean>comparing(tile -> tile.id().equals(current)).thenComparing(Tile::y));
        for (Tile tile : order) {
            float arrival = instant() ? 1 : clamp((t - 0.15f - tiles.indexOf(tile) * 0.055f) / 0.32f, 0, 1);
            if (arrival > 0) drawTile(c, tile, now, t, arrival);
        }
    }

    private void drawTile(TitleCanvas c, Tile tile, long now, float t, float arrival) {
        boolean on = tile.id().equals(current), play = tile.play(), off = play && status.serverState() == TitleStatus.Server.OFFLINE, lit = on && !off;
        String style = size(tile) + '_' + (off ? on ? "offLit" : "off" : on ? "lit" : play ? "calm" : "dark");
        float u = layout.unit(), v = u / 4, hovered = hover.getOrDefault(tile.id(), 0f), pressed = on ? 1 - clamp((now - pressedAt) / 160f, 0, 1) : 0;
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
        c.text(label(tile.id()), TitleCanvas.DISPLAY, 25 * v, small(layout.texel() == 1 ? 10 : 12), tile.x(), y + (line.isEmpty() ? 79 : 69) * v, lit ? DARK : INK, Align.CENTER);
        String family = lit ? TitleCanvas.STRONG : TitleCanvas.BODY;
        c.text(fit(c, line, family, 16 * v, 176 * v), family, 16 * v, 0, tile.x(), y + 91 * v, lit ? 0xff3a1500 : MUTED, Align.CENTER);
        ArfforniaApiDtos.NewsHeadline headline = status.news();
        if (tile.id().equals("news") && layout.k() >= 0.4f && headline != null && headline.id() != ClientConfig.TITLE_NEWS_SEEN.get()) {
            String chip = tr("gui.arffornia.title.news.new");
            float w = c.trackedWidth(chip, TitleCanvas.DISPLAY, 15, small(10), 0.05f) + 22, h = layout.small() ? 30 : 26, x = tile.x() - 62 * v, chipY = top + 10 * v;
            block(c, x - w / 2, chipY - h / 2, w, h, LIT);
            c.text(chip, TitleCanvas.DISPLAY, 15, small(10), x, chipY, DARK, Align.CENTER, 0.05f, 0);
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
        if (s.anim() != null) strip(c, TitleTextures.id("stage_" + name + "_anim.png"), s.anim(), left, top, z, t, alpha);
    }

    /** A raised block with one pixel cut at each corner, like the game's buttons. */
    private void block(TitleCanvas c, float x, float y, float w, float h, int[] colours) {
        float u = Math.min(3, h / 8);
        c.rect(x + u, y, w - 2 * u, h, colours[0]);
        c.rect(x, y + u, w, h - 2 * u, colours[0]);
        c.rect(x + u, y + u, w - 2 * u, h - 2 * u, colours[1]);
        c.rect(x + u, y + u, w - 2 * u, u * 0.75f, colours[2]);
        c.rect(x + u, y + h - 1.75f * u, w - 2 * u, u * 0.75f, colours[3]);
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

    /** What the selected tile does, one entry a paragraph. */
    private List<String> help(String id) {
        return switch (id) {
            case "play" -> switch (status.serverState()) {
                case ONLINE -> List.of(switch (status.onlinePlayers()) {
                    case 0 -> tr("gui.arffornia.title.help.play.nobody");
                    case 1 -> tr("gui.arffornia.title.help.play.one");
                    default -> tr("gui.arffornia.title.help.play.many", status.onlinePlayers());
                }, tr(firstVisit() ? "gui.arffornia.title.help.play.first" : "gui.arffornia.title.help.play.base"));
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

    private void drawBrand(TitleCanvas c, @Nullable SplashLayout splash, float t) {
        float x = TitleLayout.MARGIN, y = TitleLayout.COLUMN_TOP, wordTop = y + 45, wordHeight = 92;
        for (int i = 0; i < 3; i++) c.poly(ORANGE, x + i * 14 + 8, y - 8, x + i * 14 + 17, y - 8, x + i * 14 + 8, y + 8, x + i * 14 - 1, y + 8);
        c.text(tr("gui.arffornia.brand.eyebrow", TitleBrand.SEASON), TitleCanvas.DISPLAY, 22, small(11), x + 58, y, AMBER, Align.LEFT, 0.12f, 0);
        int[] word = TitleTextures.art().word();
        float wordWidth = wordHeight * word[0] / word[1];
        c.glow(x + 625, y + 210, 300, NIGHT, 0.72f);
        c.image(TitleTextures.id("word.png"), x - 3, wordTop, wordWidth, wordHeight, 1);
        splashLeft = 0;
        if (splash == null) return;
        // Under the last A, its raised end just below the letters.
        float letter = wordHeight * 0.96f, cx = x - 3 + wordWidth - letter / 2, cy = wordTop + wordHeight + splash.drop();
        splashLeft = cx - splash.halfWidth();
        float alpha = instant() ? 1 : clamp((t - 0.9f) / 0.3f, 0, 1), pulse = still() ? 1 : SplashLayout.pulse(t);
        splashPicture.draw(c, c.x(cx), c.y(cy), pulse, alpha);
    }

    private void drawInfo(TitleCanvas c) {
        float x = TitleLayout.MARGIN, y = 292, size = 25, min = small(12);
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
            c.text(tr("gui.arffornia.title.play.retry", status.retrySeconds()), TitleCanvas.BODY, 23, min, x, extra, GOLD, Align.LEFT, 0, TEXT_SHADOW);
        }
        ArfforniaApiDtos.ProgressionState p = status.progression();
        if (current.equals("mile") && p != null) {
            StageProgress.of(p).filter(s -> s.required() > 0).ifPresent(s -> {
                int pips = Math.min(s.required(), 10), done = (int) (s.fraction() * pips);
                for (int i = 0; i < pips; i++) c.rect(x + i * 40, extra - 6, 32, 14, i < done ? AMBER : night(0.75f));
            });
        }
    }

    // ---------------------------------------------------------------- bottom

    private float widestPlaceName(TitleCanvas c) {
        float widest = 0;
        for (ClientConfig.TitlePlace p : ClientConfig.TitlePlace.values()) widest = Math.max(widest, c.width(placeName(p), TitleCanvas.STRONG, 21, small(11)));
        return widest;
    }

    private static String placeName(ClientConfig.TitlePlace place) {
        return tr("gui.arffornia.title.place." + file(place));
    }

    private void drawBar(TitleCanvas c, long now) {
        block(c, bar.x(), bar.y(), bar.width(), bar.h(), KEY);
        float middle = bar.y() + bar.h() / 2;
        for (String id : TitleNavigation.SWITCH) {
            float x = bar.left(id), w = bar.width(id), cx = x + bar.h() / 2;
            if (w == 0) continue;
            boolean on = id.equals(current);
            if (on) {
                block(c, x, bar.y(), w, bar.h(), LIT);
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
            c.text(tr("gui.arffornia.title.place.slideshow"), TitleCanvas.BODY, 19, small(11), x + bar.h() - 2, middle, colour, Align.LEFT);
            if (slideshow()) c.rect(x, bar.y() + bar.h() - 4, w * clamp((now - placeSince) / 1000f / SLIDE_SECONDS, 0, 1), 4, on ? DARK : ORANGE);
        }
        c.text(placeName(place), TitleCanvas.STRONG, 21, small(11), bar.x() + bar.h() + bar.nameWidth() / 2, middle, INK, Align.CENTER);
    }

    private static void frame(TitleCanvas c, float x, float y, float w, float h) {
        c.rect(x, y, w, 3, TEAL);
        c.rect(x, y + h - 3, w, 3, TEAL);
        c.rect(x, y, 3, h, TEAL);
        c.rect(x + w - 3, y, 3, h, TEAL);
    }

    private void drawFooter(TitleCanvas c) {
        float x = TitleLayout.MARGIN, right = layout.width() - 60, h = layout.height(), min = small(10);
        String version = ModList.get().getModContainerById(Arffornia.MODID).map(m -> m.getModInfo().getVersion().toString()).orElse("?");
        c.text(tr("gui.arffornia.title.disclaimer"), TitleCanvas.BODY, 17, min, x, h - 20 - Math.max(26, small(11) / layout.k()), MUTED, Align.LEFT);
        c.text(tr("gui.arffornia.title.version", version, FMLLoader.versionInfo().neoForgeVersion()), TitleCanvas.BODY, 17, min, x, h - 20, MUTED, Align.LEFT);
        c.text(tr("title.credits"), TitleCanvas.BODY, 17, min, right, h - 20, MUTED, Align.RIGHT);
        if (layout.small()) return;
        float y = h - 54, size = 18;
        String confirm = tr("gui.arffornia.title.keys.select"), move = tr("gui.arffornia.title.keys.move"), enter = tr("key.keyboard.enter");
        float at = right - c.width(confirm, TitleCanvas.BODY, size, 0);
        c.text(confirm, TitleCanvas.BODY, size, 0, at, y, INK, Align.LEFT);
        float cap = c.width(enter, TitleCanvas.STRONG, 17, 0) + 26;
        at -= cap + 10;
        block(c, at, y - 17, cap, 34, KEY);
        c.text(enter, TitleCanvas.STRONG, 17, 0, at + cap / 2, y - 1, INK, Align.CENTER);
        at -= c.width(move, TitleCanvas.BODY, size, 0) + 24;
        c.text(move, TitleCanvas.BODY, size, 0, at, y, INK, Align.LEFT);
        at -= 170;
        int[][] arrows = { { -1, 0 }, { 0, -1 }, { 0, 1 }, { 1, 0 } };
        for (int[] d : arrows) {
            block(c, at, y - 17, 34, 34, KEY);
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

    private static float hash(int i, int j) {
        double v = Math.sin(i * 127.1 + j * 311.7 + 17.3) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float overshoot(float x) {
        return 1 + 2.2f * (float) Math.pow(x - 1, 3) + 1.2f * (float) Math.pow(x - 1, 2);
    }
}
