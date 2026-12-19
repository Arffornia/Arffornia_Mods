package fr.thegostsniperfr.arffornia.client.web;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import fr.thegostsniperfr.arffornia.network.ServerboundEmbedSessionPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionViewStateTest {
    private final List<CustomPacketPayload> sent = new ArrayList<>();
    private final AtomicLong now = new AtomicLong(1_000_000);
    private final ProgressionWebSession session = new ProgressionWebSession(sent::add, now::get);

    @Test
    void showsUnavailable_WhenTheServerCouldNotGetAToken() {
        session.requestSession(false, answer -> {
        });

        session.onSession("", "", 0);

        assertEquals(ProgressionViewState.UNAVAILABLE, ProgressionViewState.of(false, false, session.failed(), 0));
    }

    @Test
    void marksTheSessionFailed_WhenTheServerNeverAnswers() {
        List<Optional<ProgressionWebSession.Session>> answers = new ArrayList<>();
        session.requestSession(false, answers::add);
        now.addAndGet(15_001);

        session.tick();

        assertTrue(session.failed());
    }

    @Test
    void clearsTheFailure_WhenASessionArrives() {
        session.requestSession(false, answer -> {
        });
        session.onSession("", "", 0);

        session.onSession("https://arffornia.fr/embed/progression", "token", System.currentTimeMillis() / 1000 + 3600);

        assertFalse(session.failed());
    }

    @Test
    void retryAsksTheServerAgainAndClearsTheFailure() {
        session.requestSession(false, answer -> {
        });
        session.onSession("", "", 0);
        now.addAndGet(ProgressionWebSession.RETRY_SPACING_MS);

        session.retry();

        assertFalse(session.failed());
        assertEquals(2, sent.size());
    }

    @Test
    void retryWaits_WhileTheServerCouldStillRefuseANewToken() {
        session.requestSession(false, answer -> {
        });
        session.onSession("", "", 0);
        now.addAndGet(ServerboundEmbedSessionPacket.MINT_COOLDOWN_MS);

        boolean asked = session.retry();

        assertFalse(asked);
        assertEquals(1, sent.size());
        assertTrue(session.failed());
    }

    @Test
    void failsThePage_WhenTheWebsiteAnswersAServerError() {
        PageLoad page = new PageLoad();

        page.onLoadEnd(502);

        assertTrue(page.failed());
    }

    @Test
    void keepsThePage_WhenItLoadedWithAClientStatus() {
        PageLoad page = new PageLoad();

        page.onLoadEnd(404);

        assertFalse(page.failed());
    }

    @Test
    void staysFailed_WhenChromiumEndsTheFailedLoadAfterTheError() {
        PageLoad page = new PageLoad();
        page.onLoadFailed(-102);

        page.onLoadEnd(0);

        assertTrue(page.failed());
    }

    @Test
    void ignoresAnAbortedNavigation() {
        PageLoad page = new PageLoad();

        page.onLoadFailed(-3);

        assertFalse(page.failed());
    }

    @Test
    void keepsTheLoadedPageWithAnOfflineBadge_WhenTheSessionFails() {
        assertEquals(ProgressionViewState.OFFLINE, ProgressionViewState.of(true, false, true, 0));
    }

    @Test
    void showsUnavailable_WhenThePageFailedToLoad() {
        assertEquals(ProgressionViewState.UNAVAILABLE, ProgressionViewState.of(false, true, false, 0));
    }

    @Test
    void showsUnavailable_WhenNothingCameBackInTime() {
        assertEquals(ProgressionViewState.UNAVAILABLE, ProgressionViewState.of(false, false, false, ProgressionViewState.LOAD_TIMEOUT_MS + 1));
    }

    @Test
    void keepsLoading_WhileTheAnswerCanStillCome() {
        assertEquals(ProgressionViewState.LOADING, ProgressionViewState.of(false, false, false, 1_000));
    }

    @Test
    void showsThePage_WhenItLoadedAndTheSessionIsFine() {
        assertEquals(ProgressionViewState.READY, ProgressionViewState.of(true, false, false, 0));
    }
}
