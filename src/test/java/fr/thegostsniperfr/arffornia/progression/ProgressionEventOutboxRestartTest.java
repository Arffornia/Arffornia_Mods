package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.WorldRestart;
import fr.thegostsniperfr.arffornia.progression.ProgressionEventOutbox.Delivery;
import net.minecraft.world.level.saveddata.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressionEventOutboxRestartTest {
    private static final long TEAM = 7;
    private static final Delivery CORES = new Delivery(1, "minecraft:heart_of_the_sea", 3);

    @TempDir
    private Path world;

    private ProgressionEventOutbox afterRestart(Consumer<ProgressionEventOutbox> change) {
        return WorldRestart.after(world, new SavedData.Factory<>(ProgressionEventOutbox::new, ProgressionEventOutbox::load, null), change);
    }

    private static void deliverCores(ProgressionEventOutbox outbox) {
        outbox.addDelivery(TEAM, "delivery-1", CORES, 42, Optional.of("actor"));
    }

    @Test
    void aGoalTheWebsiteDoesNotKnowYetIsStillWaitingAfterARestart() {
        ProgressionEventOutbox outbox = afterRestart(before -> before.add(TEAM, "event-1", "create/press", 42, "actor"));

        assertEquals(List.of(new ProgressionEventOutbox.Pending(TEAM, "event-1", "create/press", 42, Optional.of("actor"), Optional.empty())),
                outbox.oldest(TEAM, 10));
    }

    @Test
    void anAnsweredGoalIsNotSentAgainAfterARestart() {
        afterRestart(before -> before.add(TEAM, "event-1", "create/press", 42, "actor"));

        ProgressionEventOutbox outbox = afterRestart(before -> before.remove(Set.of("event-1")));

        assertEquals(List.of(), outbox.oldest(TEAM, 10));
    }

    @Test
    void aDeliveryIsStillWaitingAfterARestart() {
        ProgressionEventOutbox outbox = afterRestart(ProgressionEventOutboxRestartTest::deliverCores);

        assertEquals(List.of(new ProgressionEventOutbox.Pending(TEAM, "delivery-1", "", 42, Optional.of("actor"), Optional.of(CORES))),
                outbox.deliveries(TEAM));
    }

    /** The Elevator hands its deliveries over again each time it loads. */
    @Test
    void aDeliveryHandedOverAgainAfterARestartWaitsOnce() {
        ProgressionEventOutbox outbox = afterRestart(ProgressionEventOutboxRestartTest::deliverCores);

        deliverCores(outbox);

        assertEquals(1, outbox.deliveries(TEAM).size());
    }
}
