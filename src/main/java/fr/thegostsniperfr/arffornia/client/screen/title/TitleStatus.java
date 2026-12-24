package fr.thegostsniperfr.arffornia.client.screen.title;

import com.mojang.logging.LogUtils;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.slf4j.Logger;

/**
 * The title screen's live data (spec 007 item 7): the first server of the player's list (the launcher
 * writes it, so it follows the chosen environment), pinged like the server list, and the player's
 * progression and the latest news headline from the website, in the game language (the headline cached on disk
 * per language for offline starts, fetched again when the player picks another language). The ping's MOTD gives the
 * splash line, cached on disk per language for the next start. Nothing blocks the render thread; anything slower than
 * 3 s counts as unavailable.
 */
final class TitleStatus {
    enum Server { CHECKING, ONLINE, OFFLINE, NONE }

    static final long TIMEOUT_MS = 3000;
    static final long RETRY_MS = 15_000;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ExecutorService PINGS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Arffornia title ping");
        t.setDaemon(true);
        return t;
    });
    // Fetched once per game session: reopening the title screen must not hit the website again.
    private static CompletableFuture<ArfforniaApiDtos.ProgressionState> progression;
    private static CompletableFuture<ArfforniaApiDtos.NewsHeadline> news;
    @Nullable private static String newsLanguage;

    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final MotdStore motdStore;
    private final NewsStore newsStore;
    @Nullable private ArfforniaApiDtos.NewsHeadline cachedNews;
    @Nullable private String cachedNewsLanguage;
    @Nullable private final ServerData server;
    private final CompletableFuture<Optional<String>> lastWorld;
    private long attemptAt;
    private boolean retried;
    @Nullable private Server pretended;
    private volatile boolean pinged;
    private volatile boolean failed;
    private volatile Map<String, String> motd = Map.of();

    TitleStatus(Minecraft minecraft, MotdStore motdStore, NewsStore newsStore) {
        this.motdStore = motdStore;
        this.newsStore = newsStore;
        ServerList list = new ServerList(minecraft);
        list.load();
        this.server = list.size() > 0 ? list.get(0) : null;
        ping();
        this.lastWorld = lastWorld(minecraft.getLevelSource());
        if (progression == null) {
            String uuid = minecraft.getUser().getProfileId().toString().replace("-", "");
            progression = ArfforniaApiService.getInstance().http()
                    .<ArfforniaApiDtos.ProgressionState>getJson("/players/" + uuid + "/progression/state", ArfforniaApiDtos.ProgressionState.class, "title screen progression")
                    .orTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .exceptionally(e -> null);
        }
        refreshNews(minecraft.getLanguageManager().getSelected());
    }

    private void ping() {
        attemptAt = Util.getMillis();
        failed = false;
        if (server == null) return;
        ServerData target = server;
        PINGS.execute(() -> {
            try {
                pinger.pingServer(target, () -> {}, this::onPinged);
            } catch (Exception e) {
                LOGGER.debug("Title screen ping of {} failed: {}", target.ip, e.toString());
                failed = true;
            }
        });
    }

    /** The name of the world played last; reads that one world only, off the render thread. */
    private static CompletableFuture<Optional<String>> lastWorld(LevelStorageSource worlds) {
        return CompletableFuture.supplyAsync(() -> worlds.findLevelCandidates().levels().stream()
                        .max(Comparator.comparingLong(w -> w.dataFile().toFile().lastModified())), Util.backgroundExecutor())
                .thenCompose(newest -> newest.isEmpty() ? CompletableFuture.completedFuture(List.<LevelSummary>of())
                        : worlds.loadLevelSummaries(new LevelStorageSource.LevelCandidates(List.of(newest.get()))))
                .thenApply(found -> found.stream().findFirst().map(LevelSummary::getLevelName))
                .exceptionally(e -> {
                    LOGGER.debug("No last world for the title screen: {}", e.toString());
                    return Optional.empty();
                });
    }

    Optional<String> lastWorld() {
        return lastWorld.getNow(Optional.empty());
    }

    /** Fixes the server's state and the player's progression for the screen tests; null keeps the real one. */
    void pretend(@Nullable Server state, @Nullable ArfforniaApiDtos.ProgressionState shown) {
        pretended = state;
        if (shown != null) progression = CompletableFuture.completedFuture(shown);
    }

    /** Render thread only, like the static futures it replaces. */
    private void refreshNews(String language) {
        if (!language.equals(cachedNewsLanguage)) {
            cachedNewsLanguage = language;
            cachedNews = newsStore.read(language).orElse(null);
        }
        if (news != null && language.equals(newsLanguage)) {
            return;
        }
        newsLanguage = language;
        news = ArfforniaApiService.getInstance().fetchLatestNews(language)
                .orTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .thenApply(feed -> feed == null || feed.news() == null ? null
                        : feed.news().stream().filter(NewsStore::isValid).findFirst().orElse(null))
                .exceptionally(e -> null);
        news.thenAccept(headline -> {
            if (headline != null) newsStore.write(language, headline);
        });
    }

    private void onPinged() {
        if (server != null && server.motd != null) {
            Map<String, String> lines = MotdText.splashes(server.motd);
            motd = lines;
            motdStore.write(lines);
        }
        pinged = true;
    }

    void tick() {
        pinger.tick();
        if (serverState() == Server.OFFLINE && pretended == null && Util.getMillis() - attemptAt >= RETRY_MS) {
            retried = true;
            pinger.removeAll();
            ping();
        }
    }

    void close() {
        pinger.removeAll();
    }

    @Nullable
    ServerData server() {
        return server;
    }

    Server serverState() {
        if (pretended != null) return pretended;
        if (server == null) return Server.NONE;
        // The pinger calls back only after a full status + pong exchange.
        if (pinged) return Server.ONLINE;
        if (failed || retried || Util.getMillis() - attemptAt > TIMEOUT_MS) return Server.OFFLINE;
        return Server.CHECKING;
    }

    /** Until the next try at an unreachable server. */
    int retrySeconds() {
        return pretended != null ? 12 : (int) Math.max(1, (attemptAt + RETRY_MS - Util.getMillis() + 999) / 1000);
    }

    /** The splash line per language from this screen's ping, empty until it answered. */
    Map<String, String> motd() {
        return motd;
    }

    int onlinePlayers() {
        if (pretended != null) return 3;
        return server != null && server.players != null ? server.players.online() : 0;
    }

    @Nullable
    ArfforniaApiDtos.ProgressionState progression() {
        return progression != null && progression.isDone() ? progression.getNow(null) : null;
    }

    @Nullable
    ArfforniaApiDtos.NewsHeadline news() {
        refreshNews(Minecraft.getInstance().getLanguageManager().getSelected());
        ArfforniaApiDtos.NewsHeadline fresh = news != null && news.isDone() ? news.getNow(null) : null;
        return fresh != null ? fresh : cachedNews;
    }
}
