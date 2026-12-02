package fr.thegostsniperfr.arffornia.tutorial.telemetry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** The website's tutorial events route, as the game server sees it. Completes, never exceptionally. */
public interface TutorialTelemetryClient {
    /** The ids the website settled (recorded, already known or refused for good), or empty on a failure: send again. */
    CompletableFuture<Optional<Set<UUID>>> send(List<TutorialEvent> events);
}
