package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /rocket}: a walk on the islet of the tour's finished Space Elevator, and the same command to come back. One
 * islet for every visitor, on its own row of the tutorial dimension, far from the plots. A visitor is a player who
 * stands there with their inventory saved, as in a plot, so no state has to survive a crash or a restart but the
 * player's own file, and {@link TutorialPlotGuards} and the login already cover them.
 */
public final class RocketIsland implements TutorialHooks {
    public static final RocketIsland INSTANCE = new RocketIsland();
    public static final String COMMAND = "rocket";

    public enum Visit { ARRIVED, OFF, IN_TUTORIAL, NOT_STANDING, HURT, WITH_A_PARROT, IN_QUEUE, TOO_SOON }

    private static final int ROW = -2;
    /** Above any land of the End, where the GameTests run this dimension. */
    public static final BlockPos CONTROLLER = new BlockPos(PlotAllocator.SPACING, 100, ROW * PlotAllocator.SPACING);
    private static final int CHECK_TICKS = 5, REMINDER_TICKS = 40;
    private static final int FALL = 5, MARGIN = 3;
    /** The way home is loaded before the teleport, which would otherwise load it within one tick; past this, they go anyway. */
    private static final int LONGEST_WAIT = 200;
    private static final int WAY_HOME_RADIUS = 3;
    private static final TicketType<Unit> WAY_HOME = TicketType.create("arffornia_island_way_home", (a, b) -> 0, LONGEST_WAIT);

    /** Between two walks: each one saves the player, swaps their inventory and loads the way there and back. */
    static final int COOLDOWN_TICKS = 5 * 60 * 20;
    /** When each player last went. Kept through a disconnect, or logging in again would skip the wait. */
    private static final Map<UUID, Long> LAST_VISIT = new HashMap<>();

    /** Visitors who asked to come back, and the tick they go whatever is loaded. */
    private static final Map<UUID, Long> LEAVING = new HashMap<>();

    private RocketIsland() {
    }

    public static boolean isOpen() {
        return TutorialConfig.ROCKET_ISLAND.get();
    }

    /** On the islet or falling from it: anywhere in its row of the dimension. */
    public static boolean isOn(ServerPlayer player) {
        return TutorialDimension.isIn(player)
                && Math.floorDiv((int) Math.floor(player.getZ()) + PlotAllocator.SPACING / 2, PlotAllocator.SPACING) == ROW;
    }

    public static Visit visit(ServerPlayer player) {
        ServerLevel level = player.server.getLevel(TutorialDimension.LEVEL);
        if (!isOpen() || level == null) {
            return Visit.OFF;
        }
        if (TutorialDimension.hasPlotInventory(player)) {
            return Visit.IN_TUTORIAL;
        }
        if (PlotAllocator.current().filter(plots -> plots.positionOf(player.getUUID()) > 0).isPresent()) {
            return Visit.IN_QUEUE;
        }
        if (!player.isAlive() || !player.onGround() || player.isPassenger() || player.isSleeping()) {
            return Visit.NOT_STANDING;
        }
        if (player.getLastDamageSource() != null) {
            return Visit.HURT;
        }
        // It would leave their shoulder at the first jump, and the dimension lets no animal in: it would be gone for good.
        if (!player.getShoulderEntityLeft().isEmpty() || !player.getShoulderEntityRight().isEmpty()) {
            return Visit.WITH_A_PARROT;
        }
        if (secondsToWait(player) > 0) {
            return Visit.TOO_SOON;
        }
        PlotLandmark.build(level, CONTROLLER);
        PlotAllocator.swapInventory(player, "the rocket's island");
        arrive(player, level);
        LAST_VISIT.put(player.getUUID(), (long) player.server.getTickCount());
        player.sendSystemMessage(ServerLang.translatable("chat.arffornia.island.arrived", command("chat.arffornia.island.back_button")).withStyle(ChatFormatting.GOLD));
        return Visit.ARRIVED;
    }

    private static long secondsToWait(ServerPlayer player) {
        Long last = LAST_VISIT.get(player.getUUID());
        return last == null ? 0 : secondsToWait(last, player.server.getTickCount());
    }

    static long secondsToWait(long lastVisit, long now) {
        return Math.max(0, (COOLDOWN_TICKS - (now - lastVisit) + 19) / 20);
    }

    /** Sends them back as soon as the place they left is loaded; false when they are not on the island. */
    public static boolean leave(ServerPlayer player) {
        if (!isOn(player)) {
            return false;
        }
        if (LEAVING.putIfAbsent(player.getUUID(), player.server.getTickCount() + (long) LONGEST_WAIT) == null) {
            player.getData(ModAttachments.TUTORIALS).savedInventory().ifPresent(saved -> {
                ServerLevel home = player.server.getLevel(saved.dimension());
                if (home != null) {
                    home.getChunkSource().addRegionTicket(WAY_HOME, wayHome(saved), WAY_HOME_RADIUS, Unit.INSTANCE);
                }
            });
        }
        return true;
    }

    /** {@code /rocket}: there, or back. */
    public static int toggle(ServerPlayer player) {
        if (leave(player)) {
            return 1;
        }
        if (isAstray(player)) {
            PlotAllocator.sendHome(player);
            return 1;
        }
        Visit visit = visit(player);
        String refusal = switch (visit) {
            case ARRIVED -> null;
            case OFF -> "chat.arffornia.island.closed";
            case IN_TUTORIAL -> "chat.arffornia.station.in_tutorial";
            case NOT_STANDING -> "chat.arffornia.island.not_standing";
            case HURT -> "chat.arffornia.island.hurt";
            case WITH_A_PARROT -> "chat.arffornia.island.parrot";
            case IN_QUEUE -> "chat.arffornia.island.in_queue";
            case TOO_SOON -> "chat.arffornia.island.too_soon";
        };
        if (refusal != null) {
            long wait = secondsToWait(player);
            player.sendSystemMessage(ServerLang.translatable(refusal, wait / 60, wait % 60).withStyle(ChatFormatting.RED));
        }
        return visit == Visit.ARRIVED ? 1 : 0;
    }

    /** An operator who left the island with another command: their items still wait for them. */
    private static boolean isAstray(ServerPlayer player) {
        return TutorialDimension.hasSavedInventory(player) && !TutorialDimension.isIn(player)
                && Tutorials.sessionOf(player.getUUID()).filter(session -> session.plot() != null).isEmpty();
    }

    static MutableComponent command(String key) {
        return ServerLang.translatable(key).withStyle(style -> style.withColor(ChatFormatting.YELLOW).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND)));
    }

    static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        if (now % CHECK_TICKS != 0) {
            return;
        }
        LAST_VISIT.values().removeIf(last -> secondsToWait(last, now) == 0);
        ServerLevel level = server.getLevel(TutorialDimension.LEVEL);
        if (level == null) {
            return;
        }
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (isOn(player) && player.isAlive()) {
                watch(player, level, now);
            }
        }
        LEAVING.keySet().removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            return player == null || !isOn(player);
        });
    }

    private static void watch(ServerPlayer player, ServerLevel level, long now) {
        boolean isVisitor = TutorialDimension.hasSavedInventory(player);
        if (!isVisitor && TutorialPlotGuards.isAuthor(player)) {
            return;
        }
        if (!isVisitor) {
            PlotAllocator.restore(player, true);
            return;
        }
        if (!isOpen()) {
            leave(player);
        }
        Long latest = LEAVING.get(player.getUUID());
        if (latest != null && (now >= latest || isWayHomeLoaded(player))) {
            LEAVING.remove(player.getUUID());
            PlotAllocator.sendHome(player);
            LootStash.deliver(player);
            player.displayClientMessage(ServerLang.translatable("chat.arffornia.island.home").withStyle(ChatFormatting.GREEN), true);
            return;
        }
        if (isOut(player)) {
            arrive(player, level);
        }
        if (now % REMINDER_TICKS == 0) {
            player.displayClientMessage(ServerLang.translatable("chat.arffornia.island.reminder", "/" + COMMAND).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** The square visitors walk on. */
    public static BoundingBox ground() {
        return PlotLandmark.isletBox(CONTROLLER);
    }

    private static boolean isOut(ServerPlayer player) {
        BoundingBox islet = ground();
        return player.getY() < CONTROLLER.getY() - FALL || player.getX() < islet.minX() - MARGIN || player.getX() > islet.maxX() + 1 + MARGIN
                || player.getZ() < islet.minZ() - MARGIN || player.getZ() > islet.maxZ() + 1 + MARGIN;
    }

    private static void arrive(ServerPlayer player, ServerLevel level) {
        BoundingBox islet = ground();
        PlotAllocator.teleport(player, level, islet.getCenter().getX() + 0.5, CONTROLLER.getY(), islet.maxZ() - 0.5, 180, -15);
    }

    private static ChunkPos wayHome(SavedInventory saved) {
        return new ChunkPos(BlockPos.containing(saved.x(), saved.y(), saved.z()));
    }

    private static boolean isWayHomeLoaded(ServerPlayer player) {
        return player.getData(ModAttachments.TUTORIALS).savedInventory().map(saved -> {
            ServerLevel home = player.server.getLevel(saved.dimension());
            ChunkPos middle = wayHome(saved);
            return home == null || ChunkPos.rangeClosed(middle, 1).allMatch(chunk -> home.getChunkSource().getChunkNow(chunk.x, chunk.z) != null);
        }).orElse(true);
    }

    /** Their items go back into the player file now; the login brings them home. */
    static void onLogout(ServerPlayer player) {
        LEAVING.remove(player.getUUID());
        if (isOn(player)) {
            PlotAllocator.restore(player, false);
        }
    }

    static void onServerStopping(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(RocketIsland::onLogout);
        LEAVING.clear();
        LAST_VISIT.clear();
    }

    @Override
    public void completed(TutorialSession session, ServerPlayer player, long millis) {
        if (isOpen() && session.def().id().equals(PlotAllocator.WARM_TUTORIAL)) {
            player.sendSystemMessage(ServerLang.translatable("chat.arffornia.island.offer", command("chat.arffornia.island.go_button")).withStyle(ChatFormatting.GOLD));
        }
    }
}
