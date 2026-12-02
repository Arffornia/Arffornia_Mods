package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** The website as GameTests and offline runs see it: keeps what it is sent and settles everything. */
public final class InMemoryTutorialTelemetryClient implements TutorialTelemetryClient {
    private final List<TutorialEvent> received = Collections.synchronizedList(new ArrayList<>());

    public List<TutorialEvent> received() {
        return List.copyOf(received);
    }

    @Override
    public CompletableFuture<Optional<Set<UUID>>> send(List<TutorialEvent> events) {
        received.addAll(events);
        return CompletableFuture.completedFuture(Optional.of(events.stream().map(TutorialEvent::id).collect(Collectors.toSet())));
    }
}
