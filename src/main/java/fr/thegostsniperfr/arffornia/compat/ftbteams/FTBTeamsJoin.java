package fr.thegostsniperfr.arffornia.compat.ftbteams;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

/**
 * Puts a player into a friend's FTB party team (spec 023 Join a friend): the friend's party, or a new one the friend
 * owns. Goes through FTB Teams' own invite and join, so its events (team sync, achievements) fire as usual. Only call
 * when FTB Teams is loaded.
 */
public final class FTBTeamsJoin {
    public enum Result { JOINED, ALREADY_TOGETHER, IN_ANOTHER_PARTY, NOT_OFFICER, FAILED }

    private FTBTeamsJoin() {
    }

    public static boolean together(ServerPlayer a, ServerPlayer b) {
        return FTBTeamsAPI.api().isManagerLoaded() && FTBTeamsParty.of(a.getUUID()).map(p -> p.members().contains(b.getUUID())).orElse(false);
    }

    /** True when the player is in a party team, which they must leave before joining another. */
    public static boolean inParty(ServerPlayer player) {
        return FTBTeamsParty.of(player.getUUID()).isPresent();
    }

    /** As in FTB Teams, the owner and officers of a party let players in. Without a party the player founds one. */
    public static boolean mayInvite(ServerPlayer player) {
        return FTBTeamsAPI.api().getManager().getTeamForPlayer(player).filter(Team::isPartyTeam)
                .map(party -> party.getRankForPlayer(player.getUUID()).isOfficerOrBetter()).orElse(true);
    }

    public static Result join(ServerPlayer friend, ServerPlayer joiner) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) {
            return Result.FAILED;
        }
        if (together(friend, joiner)) {
            return Result.ALREADY_TOGETHER;
        }
        if (inParty(joiner)) {
            return Result.IN_ANOTHER_PARTY;
        }
        if (!mayInvite(friend)) {
            return Result.NOT_OFFICER;
        }
        try {
            Optional<Team> current = FTBTeamsAPI.api().getManager().getTeamForPlayer(friend).filter(Team::isPartyTeam);
            Team team = current.isPresent() ? current.get()
                    : ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).createParty(friend, friend.getGameProfile().getName()).getRight();
            if (!(team instanceof PartyTeam party)) {
                return Result.FAILED;
            }
            party.invite(friend, List.of(joiner.getGameProfile()));
            party.join(joiner);
            return together(friend, joiner) ? Result.JOINED : Result.FAILED;
        } catch (CommandSyntaxException | RuntimeException e) {
            Arffornia.LOGGER.warn("Join a friend: {} could not join {}: {}", joiner.getName().getString(), friend.getName().getString(), e.getMessage());
            return Result.FAILED;
        }
    }
}
