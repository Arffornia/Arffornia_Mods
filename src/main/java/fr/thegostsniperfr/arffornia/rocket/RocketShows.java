package fr.thegostsniperfr.arffornia.rocket;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundRocketShowPacket;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** The one rocket show of each level, sent when it changes and to every player who arrives, never per tick. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class RocketShows extends SavedData {
    private static final String NAME = Arffornia.MODID + "_rocket_show";

    private Optional<RocketShow> show = Optional.empty();

    public static Optional<RocketShow> get(ServerLevel level) {
        return data(level).show;
    }

    public static void set(ServerLevel level, Optional<RocketShow> show) {
        RocketShows data = data(level);
        data.show = show;
        data.setDirty();
        PacketDistributor.sendToPlayersInDimension(level, new ClientboundRocketShowPacket(show));
    }

    private static RocketShows data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RocketShows::new, RocketShows::load, null), NAME);
    }

    private static RocketShows load(CompoundTag tag, HolderLookup.Provider registries) {
        RocketShows shows = new RocketShows();
        if (tag.contains("show")) {
            shows.show = RocketShow.CODEC.parse(NbtOps.INSTANCE, tag.get("show"))
                    .resultOrPartial(error -> Arffornia.LOGGER.error("Could not read the rocket show: {}", error));
        }
        return shows;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        show.ifPresent(s -> tag.put("show", RocketShow.CODEC.encodeStart(NbtOps.INSTANCE, s).getOrThrow()));
        return tag;
    }

    @SubscribeEvent
    public static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        send(event);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        send(event);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        send(event);
    }

    private static void send(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new ClientboundRocketShowPacket(get(player.serverLevel())));
        }
    }
}
