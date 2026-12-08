package fr.thegostsniperfr.arffornia.client.web;

import land.webgui.browser.WebBrowser;
import net.minecraft.client.Minecraft;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefMessageRouter;
import org.cef.callback.CefQueryCallback;
import org.cef.handler.CefMessageRouterHandlerAdapter;

import java.util.concurrent.CompletableFuture;

/**
 * Read-only eyes on the progression page for the playthrough harness: evaluates a script in the page and returns its
 * string result through a message router of its own. The harness still clicks through {@link WebProgressionScreen},
 * like the mouse; this only tells it where the text it looks for is drawn.
 */
public final class PlaythroughWeb {
    private static boolean installed;
    private static CompletableFuture<String> pending;

    private PlaythroughWeb() {
    }

    /** Before the page is created: the router's function only reaches pages created after it is added. */
    public static void install() {
        WebBrowser.whenReady(() -> Minecraft.getInstance().execute(() -> {
            if (installed) {
                return;
            }
            CefMessageRouter router = CefMessageRouter.create(new CefMessageRouter.CefMessageRouterConfig("arfforniaPlaythrough", "arfforniaPlaythroughCancel"));
            router.addHandler(new CefMessageRouterHandlerAdapter() {
                @Override
                public boolean onQuery(CefBrowser browser, CefFrame frame, long queryId, String request, boolean persistent, CefQueryCallback callback) {
                    CompletableFuture<String> waiting = pending;
                    if (waiting != null) {
                        waiting.complete(request);
                    }
                    callback.success("");
                    return true;
                }
            }, true);
            WebBrowser.client().addMessageRouter(router);
            installed = true;
        }));
    }

    public static boolean usable() {
        return WebProgression.usable();
    }

    /** Client thread. {@code expression} evaluates (possibly to a promise) to a string. */
    public static CompletableFuture<String> eval(String expression) {
        WebBrowser browser = WebProgression.browser();
        if (browser == null || !installed) {
            return CompletableFuture.failedFuture(new IllegalStateException(browser == null ? "no page loaded (no URL from the server yet)" : "playthrough router not installed"));
        }
        pending = new CompletableFuture<>();
        String script = "(async () => { let r; try { r = String(await (" + expression + ")); } catch (e) { r = JSON.stringify({error: String(e)}); }"
                + " if (window.arfforniaPlaythrough) window.arfforniaPlaythrough({request: r, onSuccess() {}, onFailure() {}}); })();";
        browser.executeJavaScript(script, "", 0);
        return pending;
    }

    public static String pageUrl() {
        return ProgressionWebSession.INSTANCE.url() == null ? "" : ProgressionWebSession.INSTANCE.url();
    }
}
