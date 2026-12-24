package fr.thegostsniperfr.arffornia.earlywindow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class PaintTurnTest {
    @Test
    void theHandOverWaitsForThePaintThatHasStarted() throws InterruptedException {
        PaintTurn turn = new PaintTurn();
        CountDownLatch started = new CountDownLatch(1), finish = new CountDownLatch(1);
        AtomicBoolean painted = new AtomicBoolean(), paintedBeforeHandOver = new AtomicBoolean();
        Thread paint = new Thread(() -> turn.run(() -> {
            started.countDown();
            awaitQuietly(finish);
            painted.set(true);
        }));
        Thread handOver = new Thread(() -> {
            turn.end();
            paintedBeforeHandOver.set(painted.get());
        });

        paint.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        handOver.start();
        handOver.join(200);
        finish.countDown();
        handOver.join(5000);

        assertTrue(paintedBeforeHandOver.get());
    }

    @Test
    void noPaintStartsAfterTheHandOver() {
        PaintTurn turn = new PaintTurn();
        AtomicBoolean painted = new AtomicBoolean();

        turn.end();
        turn.run(() -> painted.set(true));

        assertFalse(painted.get());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
