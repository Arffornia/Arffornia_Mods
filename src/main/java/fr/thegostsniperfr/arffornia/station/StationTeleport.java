package fr.thegostsniperfr.arffornia.station;

import fr.thegostsniperfr.arffornia.config.StationConfig;
import fr.thegostsniperfr.arffornia.tutorial.TutorialDimension;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import fr.thegostsniperfr.arffornia.zone.PlacedZones;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /station} and the Station Compass: after a warm-up standing still, the player lands on the station's spawn
 * point facing its yaw (the world spawn when no station is recorded). Moving or taking damage cancels the warm-up;
 * a cooldown follows each teleport. Pending warm-ups and cooldowns live only while the server runs.
 */
public final class StationTeleport {
    public enum Start { STARTED, COOLDOWN, IN_TUTORIAL, ALREADY_WAITING }

    public enum Cancel { MOVED, DAMAGED }

    /** Further than this from where the warm-up began counts as moving: a turn of the head or a small slide does not. */
    private static final double MOVE_TOLERANCE_SQR = 0.3 * 0.3;

    public record Destination(ServerLevel level, BlockPos pos, float yaw) {
        public GlobalPos global() {
            return GlobalPos.of(level.dimension(), pos);
        }
    }

    private record Pending(ResourceLocation zone, Vec3 from, long dueTick, int lastShown) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> LAST_TELEPORT = new HashMap<>();

    private StationTeleport() {
    }

    public static Destination destination(MinecraftServer server, ResourceLocation zone) {
        return PlacedZones.get(server).find(zone)
                .flatMap(placed -> java.util.Optional.ofNullable(server.getLevel(placed.dimension()))
                        .map(level -> new Destination(level, placed.spawn(), placed.yaw())))
                .orElseGet(() -> new Destination(server.overworld(), server.overworld().getSharedSpawnPos(),
                        server.overworld().getSharedSpawnAngle()));
    }

    public static Start start(ServerPlayer player) {
        return start(player, StationConfig.zone());
    }

    public static Start start(ServerPlayer player, ResourceLocation zone) {
        if (TutorialDimension.isIn(player)) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.station.in_tutorial").withStyle(ChatFormatting.RED));
            return Start.IN_TUTORIAL;
        }
        if (PENDING.containsKey(player.getUUID())) {
            return Start.ALREADY_WAITING;
        }
        long now = player.server.getTickCount();
        long cooldownTicks = StationConfig.COOLDOWN_SECONDS.get() * 20L;
        Long last = LAST_TELEPORT.get(player.getUUID());
        if (last != null && now - last < cooldownTicks) {
            long seconds = (cooldownTicks - (now - last) + 19) / 20;
            player.displayClientMessage(ServerLang.translatable("chat.arffornia.station.cooldown", seconds).withStyle(ChatFormatting.RED), true);
            return Start.COOLDOWN;
        }
        int warmup = StationConfig.WARMUP_SECONDS.get();
        if (warmup == 0) {
            arrive(player, zone);
            return Start.STARTED;
        }
        PENDING.put(player.getUUID(), new Pending(zone, player.position(), now + warmup * 20L, warmup));
        player.displayClientMessage(ServerLang.translatable("chat.arffornia.station.warmup", warmup).withStyle(ChatFormatting.GOLD), true);
        return Start.STARTED;
    }

    public static boolean isWaiting(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    public static void cancel(ServerPlayer player, Cancel reason) {
        if (PENDING.remove(player.getUUID()) != null) {
            player.displayClientMessage(ServerLang.translatable(reason == Cancel.MOVED
                    ? "chat.arffornia.station.cancelled_moved" : "chat.arffornia.station.cancelled_damage").withStyle(ChatFormatting.RED), true);
        }
    }

    public static void forget(UUID player) {
        PENDING.remove(player);
        LAST_TELEPORT.remove(player);
    }

    public static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Pending pending = entry.getValue();
            if (player == null || !player.isAlive()) {
                it.remove();
            } else if (player.position().distanceToSqr(pending.from()) > MOVE_TOLERANCE_SQR) {
                it.remove();
                player.displayClientMessage(ServerLang.translatable("chat.arffornia.station.cancelled_moved").withStyle(ChatFormatting.RED), true);
            } else if (now >= pending.dueTick()) {
                it.remove();
                arrive(player, pending.zone());
            } else {
                int left = (int) ((pending.dueTick() - now + 19) / 20);
                if (left != pending.lastShown()) {
                    entry.setValue(new Pending(pending.zone(), pending.from(), pending.dueTick(), left));
                    player.displayClientMessage(ServerLang.translatable("chat.arffornia.station.warmup", left).withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }

    private static void arrive(ServerPlayer player, ResourceLocation zone) {
        Destination destination = destination(player.server, zone);
        player.stopRiding();
        BlockPos pos = destination.pos();
        player.teleportTo(destination.level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, destination.yaw(), 0f);
        player.fallDistance = 0;
        LAST_TELEPORT.put(player.getUUID(), (long) player.server.getTickCount());
        destination.level().playSound(null, pos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.2f);
        player.displayClientMessage(ServerLang.translatable("chat.arffornia.station.arrived").withStyle(ChatFormatting.GREEN), true);
    }
}
