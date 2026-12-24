package fr.thegostsniperfr.arffornia.client.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ServerPayloadChecks;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import land.webgui.browser.WebBrowser;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.browser.OffscreenBrowser;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandlerAdapter;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.awt.event.KeyEvent;
import java.lang.reflect.Method;

/**
 * The website's progression viewer in WebGUI's embedded Chromium (spec 018 D2 a). One browser for the session,
 * loaded off-screen once the server sent the page URL and kept at {@link #HIDDEN_FPS} while the screen is closed
 * (the bundled JCEF has no "was hidden"; 1 fps already brings it under 1 % of a core). Closed on leaving the server.
 * WebGUI is a required client dependency; when its runtime fails the screen shows an error instead.
 * The page is loaded in the game language; picking another one reloads it on the next open.
 * <p>
 * The page talks to the game through {@code window.arfforniaQuery}, a CEF message router of its own (WebGUI's
 * {@code cefQuery} can run commands for trusted origins; this one cannot), answered only for the page's origin.
 */
public final class WebProgression {
    static final int HIDDEN_FPS = 1;

    @Nullable private static WebBrowser browser;
    private static boolean visible;
    @Nullable private static String loadedUrl;
    private static final PageLoad page = new PageLoad();
    private static long lastRetryAt;
    @Nullable private static CefMessageRouter router;
    private static boolean bridgeInstalled;
    @Nullable private static Method offscreenOf;
    private static boolean offscreenUnavailable;

    private WebProgression() {
    }

    /** From client setup: installs the bridge once the browser runtime is up. */
    public static void init() {
        ProgressionWebSession.INSTANCE.onUrl(WebProgression::reload);
        WebBrowser.addListener(new WebBrowser.Listener() {
            @Override
            public void onLoadEnd(WebBrowser loaded, String url, int status) {
                Minecraft.getInstance().execute(() -> {
                    if (loaded == browser) {
                        page.onLoadEnd(status);
                        applyZoom(loaded);
                    }
                });
            }

            @Override
            public void onLoadFailed(WebBrowser failed, String url, int errorCode, String errorText) {
                Minecraft.getInstance().execute(() -> {
                    if (failed == browser) {
                        page.onLoadFailed(errorCode);
                    }
                });
            }
        });
        WebBrowser.whenReady(() -> Minecraft.getInstance().execute(WebProgression::installBridge));
    }

    /** False when the browser runtime failed to start (missing system libraries, no download). */
    public static boolean usable() {
        return WebBrowser.usable();
    }

    /** Whether opening the page now would show it, or still load it, rather than an error. */
    public static boolean isAvailable() {
        return usable() && state(0) != ProgressionViewState.UNAVAILABLE;
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new WebProgressionScreen());
    }

    /** On joining a server: get the page URL and a token, so the first open is already rendered. */
    public static void prewarm() {
        ProgressionWebSession.INSTANCE.requestSession(false, session -> {
        });
    }

    /** On leaving a server. */
    public static void release() {
        if (browser != null) {
            browser.close();
            browser = null;
            loadedUrl = null;
        }
        page.reset();
    }

    /**
     * What the screen shows. A page Chromium could not load (website down) counts as no page, though Chromium paints
     * its own error page into the texture.
     */
    static ProgressionViewState state(long loadingForMs) {
        return ProgressionViewState.of(pageShown(), page.failed(), ProgressionWebSession.INSTANCE.failed(), loadingForMs);
    }

    private static boolean pageShown() {
        return browser != null && browser.isTextureReady() && !page.failed();
    }

    /** False while WebGUI downloads or starts its runtime: a wait then says nothing about the website. */
    static boolean runtimeReady() {
        return WebBrowser.ready() && bridgeInstalled;
    }

    /** Also spaces page reloads: with a cached token a retry sends nothing, so the session cooldown alone would not. */
    static boolean canRetry() {
        return ProgressionWebSession.INSTANCE.canAsk() && System.currentTimeMillis() - lastRetryAt >= ProgressionWebSession.RETRY_SPACING_MS;
    }

    /** Asks for a session again and loads the page anew; false (nothing done) while a retry would be refused or too soon. */
    static boolean retry() {
        if (!canRetry() || !ProgressionWebSession.INSTANCE.retry()) {
            return false;
        }
        lastRetryAt = System.currentTimeMillis();
        if (!pageShown()) {
            release();
        }
        ensureBrowser();
        return true;
    }

    @Nullable
    static WebBrowser browser() {
        ensureBrowser();
        return browser;
    }

    /** True when it started a new attempt (the screen restarts its load timer). */
    static boolean shown() {
        visible = true;
        boolean retried = false;
        ProgressionWebSession session = ProgressionWebSession.INSTANCE;
        if (!pageShown() && (page.failed() || session.failed())) {
            retried = retry();
        } else if (session.failed() && session.canAsk()) {
            // Keeps the offline badge on the loaded page until the answer says whether the website is back.
            session.requestSession(false, answer -> {
            });
        } else if (session.url() == null) {
            prewarm();
        }
        if (browser != null && !currentPageUrl().equals(loadedUrl)) {
            release();
        }
        WebBrowser current = browser();
        if (current != null) {
            present(current);
        }
        return retried;
    }

    /** Full rate, focus and the page's shown event; also for a browser created while the screen is open (after Retry). */
    private static void present(WebBrowser current) {
        var window = Minecraft.getInstance().getWindow();
        current.resize(Math.max(1, window.getWidth()), Math.max(1, window.getHeight()));
        applyZoom(current);
        current.setWindowlessFrameRate(ClientConfig.WEB_FPS.get());
        current.setFocus(true);
        current.executeJavaScript("window.dispatchEvent(new Event('arffornia:shown'))", "", 0);
        highlight(fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient.INSTANCE.viewerCard());
    }

    /**
     * Spec 023 viewer card highlight while the page is open: the {@code arffornia:highlight} window event with
     * {@code detail.milestone}, a milestone key or null. On open the page asks with the {@code highlight} request.
     */
    public static void highlight(@Nullable String milestone) {
        if (browser == null || !visible) {
            return;
        }
        String key = milestone != null && ServerPayloadChecks.isMilestoneKey(milestone) ? new com.google.gson.JsonPrimitive(milestone).toString() : "null";
        browser.executeJavaScript("window.dispatchEvent(new CustomEvent('arffornia:highlight', {detail: {milestone: " + key + "}}))", "", 0);
    }

    static void hidden() {
        visible = false;
        if (browser != null) {
            // A Ctrl held while the screen closes is released outside it: the page would keep it for the next wheel turn.
            browser.sendKeyRelease(GLFW.GLFW_KEY_LEFT_CONTROL, 0, 0);
            browser.setFocus(false);
            browser.setWindowlessFrameRate(HIDDEN_FPS);
        }
    }

    /** Chromium keeps the zoom per host and drops one set before the page loaded, hence also on every load end. */
    private static void applyZoom(WebBrowser target) {
        var window = Minecraft.getInstance().getWindow();
        target.setZoomLevel(PageZoom.level(PageZoom.factor(window.getGuiScale(), window.getWidth(), window.getHeight())));
    }

    /** True when the key went to the page with its character; false leaves it to WebGUI's own forwarding. */
    static boolean sendPrintableKey(WebBrowser target, boolean pressed, int glfwKey, int scanCode, int glfwMods) {
        char keyChar = PageKeys.keyChar(GLFW.glfwGetKeyName(glfwKey, scanCode), glfwMods);
        if (keyChar == KeyEvent.CHAR_UNDEFINED) {
            return false;
        }
        OffscreenBrowser offscreen = offscreen(target);
        if (offscreen == null) {
            return false;
        }
        offscreen.send(new KeyEvent(offscreen.eventSource(), pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED,
                System.currentTimeMillis(), PageKeys.awtModifiers(glfwMods), PageKeys.awtKeyCode(glfwKey), keyChar));
        return true;
    }

    /** WebGUI 2.0.0 has no public way to send a key event with its character, so reach its JCEF browser. */
    @Nullable
    private static OffscreenBrowser offscreen(WebBrowser target) {
        Object view = target.view();
        if (view == null || offscreenUnavailable) {
            return null;
        }
        try {
            if (offscreenOf == null) {
                Method method = view.getClass().getDeclaredMethod("browser");
                method.setAccessible(true);
                offscreenOf = method;
            }
            return offscreenOf.invoke(view) instanceof OffscreenBrowser offscreen ? offscreen : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            offscreenUnavailable = true;
            Arffornia.LOGGER.warn("Progression viewer: cannot send typed keys to the page, shortcuts may not work ({})", e.toString());
            return null;
        }
    }

    private static void installBridge() {
        if (bridgeInstalled) {
            return;
        }
        router = CefMessageRouter.create(new CefMessageRouter.CefMessageRouterConfig("arfforniaQuery", "arfforniaQueryCancel"));
        router.addHandler(new Bridge(), true);
        WebBrowser.client().addMessageRouter(router);
        bridgeInstalled = true;
        ensureBrowser();
    }

    /** A new server URL: drop the page loaded for the previous one. */
    private static void reload() {
        release();
        ensureBrowser();
    }

    private static void ensureBrowser() {
        String url = ProgressionWebSession.INSTANCE.url();
        if (browser != null || !bridgeInstalled || url == null) {
            return;
        }
        var window = Minecraft.getInstance().getWindow();
        loadedUrl = currentPageUrl();
        browser = WebBrowser.create(loadedUrl, false);
        browser.resize(Math.max(1, window.getWidth()), Math.max(1, window.getHeight()));
        browser.setWindowlessFrameRate(HIDDEN_FPS);
        if (visible) {
            present(browser);
        }
    }

    private static String currentPageUrl() {
        String url = ProgressionWebSession.INSTANCE.url();
        return url == null ? "" : ProgressionWebSession.pageUrl(url, Minecraft.getInstance().getLanguageManager().getSelected());
    }

    private static final class Bridge extends CefMessageRouterHandlerAdapter {
        @Override
        public boolean onQuery(CefBrowser cefBrowser, CefFrame frame, long queryId, String request, boolean persistent, CefQueryCallback callback) {
            String origin = frame != null && frame.isMain() ? ProgressionWebSession.originOf(frame.getURL()) : null;
            Minecraft.getInstance().execute(() -> answer(origin, request, callback));
            return true;
        }
    }

    private static void answer(@Nullable String origin, String request, CefQueryCallback callback) {
        ProgressionWebSession session = ProgressionWebSession.INSTANCE;
        if (origin == null || !origin.equals(session.origin())) {
            callback.failure(403, "untrusted origin");
            return;
        }
        JsonObject query;
        try {
            JsonElement parsed = request == null || request.length() > 4096 ? null : JsonParser.parseString(request);
            query = parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            query = null;
        }
        String type = query != null && query.has("type") && query.get("type").isJsonPrimitive() ? query.get("type").getAsString() : "";
        switch (type) {
            case "session" -> session.requestSession(query.has("renew") && query.get("renew").isJsonPrimitive() && query.get("renew").getAsBoolean(),
                    answer -> answer.ifPresentOrElse(s -> {
                        JsonObject reply = new JsonObject();
                        reply.addProperty("token", s.token());
                        reply.addProperty("expires_at", s.expiresAt());
                        callback.success(reply.toString());
                    }, () -> callback.failure(503, "no session")));
            case "target" -> {
                JsonElement milestone = query.get("milestone");
                String key = milestone == null || milestone.isJsonNull() || !milestone.isJsonPrimitive() ? null : milestone.getAsString();
                if (key != null && !ServerPayloadChecks.isMilestoneKey(key)) {
                    callback.failure(400, "bad milestone");
                    return;
                }
                session.requestTarget(key, accepted -> {
                    if (accepted) {
                        callback.success("{\"ok\":true}");
                    } else {
                        callback.failure(409, "refused");
                    }
                });
            }
            case "highlight" -> {
                JsonObject reply = new JsonObject();
                String card = fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient.INSTANCE.viewerCard();
                reply.addProperty("milestone", card != null && ServerPayloadChecks.isMilestoneKey(card) ? card : null);
                callback.success(reply.toString());
            }
            case "tour" -> callback.success(TourPage.answer(SyncedProgressionState.tour(), WebProgression::itemName).toString());
            default -> callback.failure(400, "unknown request");
        }
    }

    private static String itemName(String itemId) {
        Item item = SpaceElevatorBlockEntity.requiredItem(itemId);
        return item == null ? itemId : item.getDescription().getString();
    }
}
