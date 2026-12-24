package fr.thegostsniperfr.arffornia.client.web;

import fr.thegostsniperfr.arffornia.api.ApiText;
import fr.thegostsniperfr.arffornia.network.ServerboundEmbedSessionPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTargetMilestoneKeyPacket;
import fr.thegostsniperfr.arffornia.progression.web.ProgressionWebHooks;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Client side of the in-game progression page, without the browser: the page URL and the player's read-only token
 * from the server, and the page's pending questions (a token, a target). Runs on the client thread.
 */
public final class ProgressionWebSession implements ProgressionWebHooks.Client {
    public record Session(String token, long expiresAt) {
        @Override
        public String toString() {
            return "Session[expiresAt=" + expiresAt + "]";
        }
    }

    public static final ProgressionWebSession INSTANCE = new ProgressionWebSession();

    private static final long TIMEOUT_MS = 15_000;
    /** The server's mint cooldown plus a margin: it stamps a request at the tick that handles it, after network delay. */
    static final long RETRY_SPACING_MS = ServerboundEmbedSessionPacket.MINT_COOLDOWN_MS + 1_000;
    /** How often a failed session is asked for again with no screen open, so the graph comes back with the website. */
    private static final long BACKGROUND_RETRY_MS = 60_000;
    private static final long MIN_REMAINING_SECONDS = 60;

    private static final Set<String> PAGE_LOCALES = Set.of("en", "fr");

    @Nullable private String url;
    @Nullable private Session session;
    private final List<Consumer<Optional<Session>>> sessionWaiters = new ArrayList<>();
    private long sessionAskedAt;
    private boolean failed;
    @Nullable private Consumer<Boolean> targetWaiter;
    @Nullable private String targetKey;
    private long targetAskedAt;
    private Runnable onUrl = () -> {
    };
    private final Consumer<CustomPacketPayload> toServer;
    private final LongSupplier clock;

    private ProgressionWebSession() {
        this(payload -> PacketDistributor.sendToServer(payload), System::currentTimeMillis);
    }

    ProgressionWebSession(Consumer<CustomPacketPayload> toServer, LongSupplier clock) {
        this.toServer = toServer;
        this.clock = clock;
    }

    /** True when the last session request ended without a token (the server could not reach the website, or no answer). */
    boolean failed() {
        return failed;
    }

    /**
     * False while the server would refuse a new token (one mint per player per {@link ServerboundEmbedSessionPacket#MINT_COOLDOWN_MS}):
     * asking then gets an instant empty answer even when the website is back.
     */
    boolean canAsk() {
        return clock.getAsLong() - sessionAskedAt >= RETRY_SPACING_MS;
    }

    /** Asks the server again, clearing the failure so the screen shows loading meanwhile. False inside the cooldown. */
    boolean retry() {
        if (!canAsk()) {
            return false;
        }
        failed = false;
        requestSession(false, answer -> {
        });
        return true;
    }

    /** Called once the page URL is known, to load the page off-screen. */
    public void onUrl(Runnable listener) {
        onUrl = listener;
    }

    @Nullable
    public String url() {
        return url;
    }

    /** The page origin the bridge answers, or null while no URL is known. */
    @Nullable
    public String origin() {
        return originOf(url);
    }

    @Nullable
    public static String originOf(@Nullable String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("https") && !scheme.equals("http") || uri.getHost() == null) {
                return null;
            }
            return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void requestSession(boolean renew, Consumer<Optional<Session>> done) {
        long nowSeconds = clock.getAsLong() / 1000;
        if (!renew && session != null && session.expiresAt() - nowSeconds > MIN_REMAINING_SECONDS) {
            done.accept(Optional.of(session));
            return;
        }
        sessionWaiters.add(done);
        if (sessionWaiters.size() == 1 || clock.getAsLong() - sessionAskedAt > TIMEOUT_MS) {
            sessionAskedAt = clock.getAsLong();
            toServer.accept(new ServerboundEmbedSessionPacket(renew));
        }
    }

    @Override
    public void onSession(String pageUrl, String token, long expiresAt) {
        boolean urlChanged = false;
        if (originOf(pageUrl) != null && !pageUrl.equals(url)) {
            url = pageUrl;
            urlChanged = true;
        }
        session = token.isEmpty() ? null : new Session(token, expiresAt);
        failed = session == null;
        List<Consumer<Optional<Session>>> waiters = List.copyOf(sessionWaiters);
        sessionWaiters.clear();
        waiters.forEach(waiter -> waiter.accept(Optional.ofNullable(session)));
        if (urlChanged) {
            onUrl.run();
        }
    }

    /** One target at a time; a second request while one is pending is refused. */
    public void requestTarget(@Nullable String milestoneKey, Consumer<Boolean> done) {
        if (targetWaiter != null) {
            done.accept(false);
            return;
        }
        targetWaiter = done;
        targetKey = milestoneKey;
        targetAskedAt = clock.getAsLong();
        toServer.accept(new ServerboundTargetMilestoneKeyPacket(Optional.ofNullable(milestoneKey)));
    }

    @Override
    public void onTargetResult(@Nullable String milestoneKey, boolean accepted) {
        if (targetWaiter == null || !Objects.equals(milestoneKey, targetKey)) {
            return;
        }
        Consumer<Boolean> waiter = targetWaiter;
        targetWaiter = null;
        targetKey = null;
        waiter.accept(accepted);
    }

    /** Fails questions the server never answered (an old server, a lost packet). */
    public void tick() {
        long now = clock.getAsLong();
        if (!sessionWaiters.isEmpty() && now - sessionAskedAt > TIMEOUT_MS) {
            failed = true;
            List<Consumer<Optional<Session>>> waiters = List.copyOf(sessionWaiters);
            sessionWaiters.clear();
            waiters.forEach(waiter -> waiter.accept(Optional.empty()));
        }
        if (failed && sessionWaiters.isEmpty() && now - sessionAskedAt >= BACKGROUND_RETRY_MS) {
            // Still failed until the answer: what offers the graph must not come back for the time of a question.
            requestSession(false, answer -> {
            });
        }
        if (targetWaiter != null && now - targetAskedAt > TIMEOUT_MS) {
            onTargetResult(targetKey, false);
        }
    }

    /** On leaving a server: the next one may serve another site. */
    public void clear() {
        url = null;
        session = null;
        failed = false;
        List<Consumer<Optional<Session>>> waiters = List.copyOf(sessionWaiters);
        sessionWaiters.clear();
        waiters.forEach(waiter -> waiter.accept(Optional.empty()));
        if (targetWaiter != null) {
            onTargetResult(targetKey, false);
        }
    }

    /**
     * The page URL with {@code ?locale=} in the game language. The website pages default to French, so a language
     * they do not serve asks for English, like the API does.
     */
    public static String pageUrl(String url, String minecraftLanguage) {
        boolean served = PAGE_LOCALES.contains(ApiText.toApiLocale(minecraftLanguage));
        return ApiText.withLocale(url, served ? minecraftLanguage : "en_us");
    }
}
