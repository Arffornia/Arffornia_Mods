package fr.thegostsniperfr.arffornia.compat.ftbteams;

import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.trigger.TriggerEvent;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.event.PlayerJoinedPartyTeamEvent;
import dev.ftb.mods.ftbteams.api.event.PlayerLeftPartyTeamEvent;
import dev.ftb.mods.ftbteams.api.event.PlayerTransferredTeamOwnershipEvent;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Mirrors each player's FTB party team to the backend. Every call states the full current team with the time it
 * was observed, so lost or reordered calls are repaired by the next one (team change or login).
 */
public class FTBTeamsEventHandler {

    public FTBTeamsEventHandler() {
        TeamEvent.PLAYER_JOINED_PARTY.register(this::onPlayerJoinedTeam);
        TeamEvent.PLAYER_LEFT_PARTY.register(this::onPlayerLeftTeam);
        TeamEvent.OWNERSHIP_TRANSFERRED.register(this::onOwnershipTransferred);
    }

    public void onPlayerJoinedTeam(PlayerJoinedPartyTeamEvent event) {
        if (event.getPlayer().level().isClientSide()) return;

        UUID playerUuid = event.getPlayer().getUUID();
        Team team = event.getTeam();
        Arffornia.LOGGER.info("Player {} joined party team {}", playerUuid, team.getId());
        TriggerBus.fire(event.getPlayer(), TriggerEvent.of("team_joined"));
        PlayerRefreshRetries.afterTeamSync(event.getPlayer(),
                ProgressionBackends.get().syncPlayerTeam(playerUuid, team.getId(), team.getName().getString(), team.getOwner(), System.currentTimeMillis()));
    }

    public void onPlayerLeftTeam(PlayerLeftPartyTeamEvent event) {
        ServerPlayer player = event.getPlayer();
        UUID playerUuid = event.getPlayerId();
        Arffornia.LOGGER.info("Player {} left a party team", playerUuid);
        CompletableFuture<Boolean> sync = ProgressionBackends.get().syncPlayerTeam(playerUuid, null, null, null, System.currentTimeMillis());
        if (player != null) {
            PlayerRefreshRetries.afterTeamSync(player, sync);
            return;
        }
        // Kicked while offline: the left team may now be retired, and only the stored progressions say which it was.
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            sync.thenAcceptAsync(success -> Progressions.refreshAll(server), server);
        }
    }

    /** FTB Teams lets an owner leave right after giving the team away, without a word about what they leave behind. */
    public void onOwnershipTransferred(PlayerTransferredTeamOwnershipEvent event) {
        ServerPlayer formerOwner = event.getFrom();
        // The event names whoever ran the command: nobody for the console, an outsider for an admin.
        if (formerOwner == null || !event.getTeam().getMembers().contains(formerOwner.getUUID())) return;

        String newOwner = event.getToProfile().getName();
        formerOwner.sendSystemMessage(Component.translatable("chat.arffornia.team.given_away", newOwner).withStyle(ChatFormatting.YELLOW));
        // The team screen, with its Leave button, is still open and hides the chat: only a card shows above it.
        PacketDistributor.sendToPlayer(formerOwner, new ClientboundTeamNewsPacket(new ItemStack(ModBlocks.SPACE_ELEVATOR.get()),
                Component.translatable("toast.arffornia.team_given_away.title"),
                List.of(Component.translatable("toast.arffornia.team_given_away.stays"), Component.translatable("toast.arffornia.team_given_away.undo", newOwner))));
    }

    /** Sends the player's current party team. Call on the server thread so the read and the timestamp agree. */
    public static CompletableFuture<Boolean> syncCurrentTeam(UUID playerUuid) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) return CompletableFuture.completedFuture(false);

        Optional<Team> party = FTBTeamsAPI.api().getManager().getTeamForPlayerID(playerUuid).filter(Team::isPartyTeam);
        return ProgressionBackends.get().syncPlayerTeam(
                playerUuid,
                party.map(Team::getId).orElse(null),
                party.map(team -> team.getName().getString()).orElse(null),
                party.map(Team::getOwner).orElse(null),
                System.currentTimeMillis());
    }
}
