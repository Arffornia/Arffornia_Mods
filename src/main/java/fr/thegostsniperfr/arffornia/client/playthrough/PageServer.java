package fr.thegostsniperfr.arffornia.client.playthrough;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.thegostsniperfr.arffornia.Arffornia;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * Serves the committed snapshot of the website's progression viewer ({@code src/test/playthrough/web}, refreshed by
 * {@code tools/playthrough/refresh-web.sh}) on loopback, so a playthrough never depends on staging, which sleeps at
 * night and is unreachable from CI at times. The player state is the {@code page_state} fixture's, as before.
 */
final class PageServer {
    static final String DIR_PROPERTY = "arffornia.playthroughWeb";
    static final String PAGE = "/embed/progression";
    private static final Map<String, String> TYPES = Map.of(
            "html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8",
            "css", "text/css; charset=utf-8",
            "json", "application/json",
            "png", "image/png",
            "woff2", "font/woff2");

    private PageServer() {
    }

    /** The page URL to hand the backend, or null when no snapshot directory is set (a live website is used). */
    static String startIfConfigured() throws IOException {
        String dir = System.getProperty(DIR_PROPERTY, "");
        if (dir.isBlank()) {
            return null;
        }
        Path root = Path.of(dir).toAbsolutePath().normalize();
        if (!Files.isRegularFile(root.resolve("embed/progression.en.html"))) {
            throw new IOException("no viewer snapshot in " + root + " (run tools/playthrough/refresh-web.sh)");
        }
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                serve(root, exchange);
            } catch (IOException e) {
                Arffornia.LOGGER.warn("Playthrough page server: {} {}", exchange.getRequestURI(), e.toString());
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + PAGE;
        Arffornia.LOGGER.info("Playthrough page server: {} from {}", url, root);
        return url;
    }

    private static void serve(Path root, HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        Path file;
        String query = exchange.getRequestURI().getQuery();
        String locale = query != null && query.contains("locale=fr") ? "fr" : "en";
        if (path.equals(PAGE)) {
            file = root.resolve("embed/progression." + locale + ".html");
        } else if (path.equals("/api/progression/item-names")) {
            file = root.resolve("api/progression/item-names." + locale + ".json");
        } else if (path.equals("/api/progression/model")) {
            file = root.resolve("api/progression/model.json");
        } else {
            file = root.resolve(path.substring(1)).normalize();
        }
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            // The state endpoint answers 404 like the website does for a player without progression, until the
            // page_state fixture stands in for it; anything else missing means the snapshot is incomplete.
            if (!path.equals("/api/embed/progression/state") && !path.equals("/favicon.ico")) {
                Arffornia.LOGGER.warn("Playthrough page server: {} is not in the viewer snapshot", path);
            }
            send(exchange, 404, "application/json", "{\"message\":\"not in the viewer snapshot\"}".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String name = file.getFileName().toString();
        String type = TYPES.getOrDefault(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), "application/octet-stream");
        send(exchange, 200, type, Files.readAllBytes(file));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
