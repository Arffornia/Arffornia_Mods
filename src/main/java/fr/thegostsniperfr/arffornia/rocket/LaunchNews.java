package fr.thegostsniperfr.arffornia.rocket;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsParty;
import fr.thegostsniperfr.arffornia.crate.StageKeys;
import fr.thegostsniperfr.arffornia.network.ClientboundFarLaunchPacket;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** Tells everyone within {@link FarView#RANGE} of a site that its rocket leaves. */
public final class LaunchNews {
    private LaunchNews() {
    }

    /** Players beside the site get it too: they may walk away during the flight. */
    public static void send(ServerLevel level, SpaceElevatorBlockEntity elevator, RocketShow show) {
        if (TutorialDimension.is(level)) {
            return;
        }
        var post = elevator.getBlockPos();
        ClientboundFarLaunchPacket packet = new ClientboundFarLaunchPacket(post, elevator.facing(), show, elevator.colour(),
                StringUtil.truncateStringIfNecessary(StringUtil.filterText(teamName(level.getServer(), elevator.getLinkedProgressionId())), ClientboundFarLaunchPacket.LONGEST_NAME, false));
        for (ServerPlayer player : level.players()) {
            if (FarView.isInRange(player.getX() - post.getX(), player.getZ() - post.getZ())) {
                PacketDistributor.sendToPlayer(player, packet);
            }
        }
    }

    /** The party's name, or the name of a player on their own. */
    private static String teamName(MinecraftServer server, long progressionId) {
        Optional<ServerPlayer> online = server.getPlayerList().getPlayers().stream().filter(player -> Progressions.activeProgressionOf(player) == progressionId).findFirst();
        Optional<String> party = !ModList.get().isLoaded("ftbteams") ? Optional.empty()
                : online.map(ServerPlayer::getUUID).or(() -> StageKeys.membersOf(server, progressionId).stream().findFirst()).flatMap(FTBTeamsParty::name);
        return party.or(() -> online.map(player -> player.getGameProfile().getName())).orElse("");
    }
}
