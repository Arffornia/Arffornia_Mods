package fr.thegostsniperfr.arffornia.star;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundStarPacket;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Spike: how much of the star the server has built. One piece per evening lift; the client draws the rest from it. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StarState extends SavedData {
    public static final int TOTAL = 60;
    public static final int MAX_TEAMS = 8;
    private static final String NAME = Arffornia.MODID + "_star";

    private int pieces;
    private int teams;

    public static StarState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(StarState::new, StarState::load, null), NAME);
    }

    private static StarState load(CompoundTag tag, HolderLookup.Provider registries) {
        StarState state = new StarState();
        state.pieces = tag.getInt("pieces");
        state.teams = tag.getInt("teams");
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("pieces", pieces);
        tag.putInt("teams", teams);
        return tag;
    }

    public int pieces() {
        return pieces;
    }

    public void set(MinecraftServer server, int newPieces, int newTeams) {
        boolean arrival = newPieces > pieces;
        pieces = Mth.clamp(newPieces, 0, TOTAL);
        teams = Mth.clamp(newTeams, 0, MAX_TEAMS);
        setDirty();
        PacketDistributor.sendToAllPlayers(new ClientboundStarPacket(pieces, teams, arrival));
    }

    public int teams() {
        return teams;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StarState state = get(player.server);
            PacketDistributor.sendToPlayer(player, new ClientboundStarPacket(state.pieces, state.teams, false));
        }
    }
}
