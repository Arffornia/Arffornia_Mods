package fr.thegostsniperfr.arffornia.progression;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JoinSyncTest {
    private final Queue<Supplier<CompletableFuture<Boolean>>> answers = new ArrayDeque<>();
    private final Queue<Runnable> delayed = new ArrayDeque<>();
    private final List<Long> delays = new ArrayList<>();
    private final AtomicBoolean online = new AtomicBoolean(true);
    private final AtomicInteger registered = new AtomicInteger();
    private final AtomicInteger warnings = new AtomicInteger();

    private final JoinSync sync = new JoinSync(() -> answers.remove().get(), online::get, registered::incrementAndGet, warnings::incrementAndGet,
            ticks -> ticks == 0 ? Runnable::run : task -> {
                delays.add(ticks);
                delayed.add(task);
            });

    private void answer(boolean success) {
        answers.add(() -> CompletableFuture.completedFuture(success));
    }

    @Test
    void playerWhoJoinsDuringAnOutageIsSyncedOnceTheWebsiteAnswers() {
        answer(false);
        answers.add(() -> CompletableFuture.failedFuture(new IllegalStateException("no token")));
        answer(true);

        sync.attempt(1);
        delayed.remove().run();
        delayed.remove().run();

        assertEquals(1, registered.get());
        assertEquals(1, warnings.get());
        assertEquals(List.of(100L, 200L), delays);
        assertTrue(delayed.isEmpty());
    }

    @Test
    void playerWhoLeftIsNotSyncedAgain() {
        answer(false);

        sync.attempt(1);
        online.set(false);
        delayed.remove().run();

        assertEquals(0, registered.get());
        assertTrue(delayed.isEmpty());
    }

    @Test
    void answerThatComesAfterThePlayerLeftDoesNothing() {
        CompletableFuture<Boolean> late = new CompletableFuture<>();
        answers.add(() -> late);

        sync.attempt(1);
        online.set(false);
        late.complete(true);

        assertEquals(0, registered.get());
        assertEquals(0, warnings.get());
    }
}
