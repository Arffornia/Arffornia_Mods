package fr.thegostsniperfr.arffornia.compat.ftbteams;

import fr.thegostsniperfr.arffornia.WorldRestart;
import fr.thegostsniperfr.arffornia.compat.ftbteams.TeamDepartures.Departure;
import net.minecraft.world.level.saveddata.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TeamDeparturesRestartTest {
    private static final Departure LEFT = new Departure(new UUID(0, 1), 42);

    @TempDir
    private Path world;

    private TeamDepartures afterRestart(Consumer<TeamDepartures> change) {
        return WorldRestart.after(world, new SavedData.Factory<>(TeamDepartures::new, TeamDepartures::load, null), change);
    }

    @Test
    void aDepartureTheWebsiteDidNotConfirmIsStillWaitingAfterARestart() {
        TeamDepartures departures = afterRestart(before -> before.add(LEFT));

        assertEquals(Optional.of(LEFT), departures.oldestOf(LEFT.player()));
    }

    @Test
    void aConfirmedDepartureIsNotSentAgainAfterARestart() {
        afterRestart(before -> before.add(LEFT));

        TeamDepartures departures = afterRestart(before -> before.settle(LEFT));

        assertEquals(Optional.empty(), departures.oldestOf(LEFT.player()));
    }
}
