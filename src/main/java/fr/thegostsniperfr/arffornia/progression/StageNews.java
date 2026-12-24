package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundStageOpenedPacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player once that their team is at a new stage, at the lift-off of the flight that celebrates it. The stage
 * itself is open long before. What a player was told is saved with them and compared every tick, so somebody away, in a
 * tutorial plot, or a server that stopped in between, needs no case of its own.
 */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class StageNews {
    public record Told(long progressionId, int stage) {
        static final Told NOTHING = new Told(ModAttachments.NO_PROGRESSION, 0);
        static final Codec<Told> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("progression").forGetter(Told::progressionId),
                Codec.INT.fieldOf("stage").forGetter(Told::stage)
        ).apply(instance, Told::new));
    }

    private StageNews() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        event.getServer().getPlayerList().getPlayers().forEach(StageNews::tell);
    }

    public static void tell(ServerPlayer player) {
        MinecraftServer server = player.server;
        long team = player.getData(ModAttachments.ACTIVE_PROGRESSION);
        ProgressionSnapshot now = Progressions.find(server, team).filter(ProgressionSnapshot::isKeyedStateKnown).orElse(null);
        if (now == null) {
            return;
        }
        int stage = Math.max(1, now.openStage());
        Told told = player.getData(ModAttachments.STAGE_TOLD);
        if (told.progressionId() == team && told.stage() == stage) {
            return;
        }
        boolean isNews = told.progressionId() == team && told.stage() < stage;
        if (isNews && (!player.isAlive() || TutorialDimension.hasPlotInventory(player) || SpaceElevatorBlockEntity.holdsStageNews(server, team, stage))) {
            return;
        }
        player.setData(ModAttachments.STAGE_TOLD, new Told(team, stage));
        if (isNews) {
            int goals = (int) ProgressionModels.current(server).milestones().values().stream().filter(goal -> goal.stage() == stage).count();
            PacketDistributor.sendToPlayer(player, new ClientboundStageOpenedPacket(stage, goals, now.targetKey() != null && !now.completedKeys().contains(now.targetKey()), SpaceElevatorBlockEntity.isStageLiftingOff(server, team)));
        }
    }
}
