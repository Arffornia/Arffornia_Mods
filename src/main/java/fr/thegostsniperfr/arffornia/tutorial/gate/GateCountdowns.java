package fr.thegostsniperfr.arffornia.tutorial.gate;

import fr.thegostsniperfr.arffornia.command.tutorial.TutorialCommand;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import fr.thegostsniperfr.arffornia.util.Permissions;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Who stands on a gate and since when: 3 s on the pad starts the tutorial, stepping off cancels. A gate fires once per
 * visit, so a player who stays on it after a queue answer is not asked again. Server thread only.
 */
public final class GateCountdowns {
    static final int COUNTDOWN_TICKS = 3 * 20;
    /** A player is still on the pad if they touched it in the last ticks (entityInside runs every tick). */
    private static final int GRACE_TICKS = 2;

    private static final class Visit {
        final BlockPos gate;
        final ResourceLocation tutorial;
        final long since;
        long lastSeen;
        boolean fired;

        Visit(BlockPos gate, ResourceLocation tutorial, long now) {
            this.gate = gate;
            this.tutorial = tutorial;
            this.since = now;
            this.lastSeen = now;
        }
    }

    private static final Map<UUID, Visit> VISITS = new HashMap<>();
    private static long ticks;

    private GateCountdowns() {
    }

    static void touch(ServerPlayer player, BlockPos gate, ResourceLocation tutorial) {
        Visit visit = VISITS.get(player.getUUID());
        if (visit == null || !visit.gate.equals(gate)) {
            if (!PermissionAPI.getPermission(player, Permissions.TUTORIAL_PLAY) || isBusy(player, tutorial)) {
                return;
            }
            VISITS.put(player.getUUID(), new Visit(gate.immutable(), tutorial, ticks));
            return;
        }
        visit.lastSeen = ticks;
    }

    /** A world tutorial does not count: "First steps" starts by itself on the first join, and the tour takes over from it. */
    private static boolean isBusy(ServerPlayer player, ResourceLocation tutorial) {
        return Tutorials.sessionOf(player.getUUID())
                .map(session -> session.def().space().isInstanced() || session.def().id().equals(tutorial))
                .orElse(false);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        Iterator<Map.Entry<UUID, Visit>> it = VISITS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Visit> entry = it.next();
            Visit visit = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || ticks - visit.lastSeen > GRACE_TICKS) {
                if (player != null && !visit.fired) {
                    player.displayClientMessage(ServerLang.translatable("gui.arffornia.tutorial.gate.cancelled").withStyle(ChatFormatting.GRAY), true);
                }
                it.remove();
                continue;
            }
            if (visit.fired) {
                continue;
            }
            long elapsed = ticks - visit.since;
            if (elapsed >= COUNTDOWN_TICKS) {
                visit.fired = true;
                TutorialCommand.begin(player, visit.tutorial, "gate");
            } else if (elapsed % 20 == 0) {
                player.displayClientMessage(ServerLang.translatable("gui.arffornia.tutorial.gate.countdown", (COUNTDOWN_TICKS - elapsed) / 20)
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
    }
}
