package fr.thegostsniperfr.arffornia.compat.ftbteams;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** A player's FTB party team, for team achievements. Only call when FTB Teams is loaded. */
public final class FTBTeamsParty {
    public record Party(String id, Set<UUID> members) {
    }

    private FTBTeamsParty() {
    }

    public static Optional<Party> of(UUID player) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) {
            return Optional.empty();
        }
        return FTBTeamsAPI.api().getManager().getTeamForPlayerID(player).filter(Team::isPartyTeam)
                .map(team -> new Party(team.getId().toString(), Set.copyOf(team.getMembers())));
    }

    public static Optional<String> name(UUID player) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) {
            return Optional.empty();
        }
        return FTBTeamsAPI.api().getManager().getTeamForPlayerID(player).filter(Team::isPartyTeam)
                .map(team -> team.getName().getString());
    }
}
