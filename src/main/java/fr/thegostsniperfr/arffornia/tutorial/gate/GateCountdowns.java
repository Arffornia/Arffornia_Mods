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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.server.permission.PermissionAPI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who stands on a gate and since when: 3 s on the pad starts the tutorial, stepping off cancels. A gate fires once per
 * visit, so a player who stays on it after a queue answer, or whom a tutorial gives back to it, is not taken again.
 * Server thread only.
 */
public final class GateCountdowns {
    static final int COUNTDOWN_TICKS = 3 * 20;
    /** A player is still on the pad if they touched it in the last ticks (entityInside runs every tick). */
    private static final int GRACE_TICKS = 2;
    /** A jump does not count as stepping off. */
    private static final double JUMP_HEIGHT = 2;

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

    /** The player logged in or a tutorial sent them back to where they were. On a gate, they must step off before it counts. */
    public static void placed(ServerPlayer player) {
        VISITS.remove(player.getUUID());
        AABB below = player.getBoundingBox().expandTowards(0, -JUMP_HEIGHT, 0);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(below.getMinPosition()), BlockPos.containing(below.getMaxPosition()))) {
            BlockEntity block = player.level().getBlockEntity(pos);
            if (block instanceof TutorialGateBlockEntity gate) {
                Visit visit = new Visit(pos.immutable(), gate.tutorial(), ticks);
                visit.fired = true;
                VISITS.put(player.getUUID(), visit);
                return;
            }
        }
    }

    private static boolean isAbove(ServerPlayer player, BlockPos gate) {
        return player.getBoundingBox().expandTowards(0, -JUMP_HEIGHT, 0).intersects(new AABB(gate))
                && player.level().getBlockEntity(gate) instanceof TutorialGateBlockEntity;
    }

    /** A world tutorial does not count: "First steps" starts by itself on the first join, and the tour takes over from it. */
    private static boolean isBusy(ServerPlayer player, ResourceLocation tutorial) {
        return Tutorials.sessionOf(player.getUUID())
                .map(session -> session.def().space().isInstanced() || session.def().id().equals(tutorial))
                .orElse(false);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        // Started after the loop: a start can send the player home from another plot, which writes in VISITS.
        List<Runnable> starts = new ArrayList<>();
        Iterator<Map.Entry<UUID, Visit>> it = VISITS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Visit> entry = it.next();
            Visit visit = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            boolean left = player == null || (visit.fired ? !isAbove(player, visit.gate) : ticks - visit.lastSeen > GRACE_TICKS);
            if (left) {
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
                starts.add(() -> TutorialCommand.begin(player, visit.tutorial, "gate"));
            } else if (elapsed % 20 == 0) {
                player.displayClientMessage(ServerLang.translatable("gui.arffornia.tutorial.gate.countdown", (COUNTDOWN_TICKS - elapsed) / 20)
                        .withStyle(ChatFormatting.AQUA), true);
            }
        }
        starts.forEach(Runnable::run);
    }
}
