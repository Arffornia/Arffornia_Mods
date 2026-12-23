package fr.thegostsniperfr.arffornia.scene;

import net.minecraft.world.level.levelgen.Heightmap;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * {@code make rocket-demo}: a flat world to play by hand, no picture taken. The player holds the kit and what its three
 * phases cost; once the site stands, a goal is always set, with what it asks for in the inventory: the first for the
 * hand, the next ones for a hopper. The second goal opens stage 3, so the site grows and the boosters fly.
 */
public final class RocketDemo {
    public static final String SCENE = "rocket_demo";
    private static final int CHECK_TICKS = 20, STAGE_AFTER = 2, OPENED_STAGE = 3;
    private static final List<List<String>> GOALS = List.of(
            List.of("iron_ingot 32", "copper_ingot 16"),
            List.of("iron_ingot 32", "gold_ingot 16", "redstone 32"),
            List.of("iron_ingot 32", "gold_ingot 16", "redstone 32", "quartz 16"));

    private static int given;

    private RocketDemo() {
    }

    public static void start(MinecraftServer server) {
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        SceneBuilder.prepareWorld(server, server.overworld(), player);
        ProgressionSnapshot team = Progressions.find(server, Progressions.activeProgressionOf(player)).orElseThrow();
        Progressions.store(server, new ProgressionSnapshot(team.id(), team.completedMilestones(), null, false, team.completedKeys(), 1));
        Vec3 at = player.position();
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(server.overworld(), at.x, server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) at.x, (int) at.z), at.z, 180, 0);
        player.getInventory().clearContent();
        give(player, ModBlocks.SPACE_ELEVATOR.get().asItem(), 1);
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            ElevatorPhases.cost(phase).forEach(cost -> give(player, cost.item(), cost.count()));
        }
        give(player, Items.HOPPER, 4);
        give(player, Items.CHEST, 2);
        give(player, Items.COOKED_BEEF, 32);
    }

    /** Sets the next goal as soon as the team has none, and opens the stage once the rocket has gone up twice. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_TICKS != 0 || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        Optional<SpaceElevatorBlockEntity> site = ElevatorSite.elevatorsNear(player.serverLevel(), player.blockPosition(), 200).stream()
                .filter(elevator -> elevator.phase() >= ElevatorPhases.LAST).findFirst();
        if (site.isEmpty()) {
            return;
        }
        SpaceElevatorBlockEntity elevator = site.get();
        ProgressionSnapshot team = Progressions.find(server, elevator.getLinkedProgressionId()).orElseThrow();
        if (given > 0 && !team.completedKeys().contains(key(given))) {
            return;
        }
        List<String> asked = GOALS.get(Math.min(given, GOALS.size() - 1));
        int stage = given >= STAGE_AFTER ? OPENED_STAGE : 1;
        given++;
        RocketScene.goal(server, elevator, key(given), stage, asked);
        for (String line : asked) {
            String[] part = line.split(" ");
            give(player, RocketScene.item(part[0]), Integer.parseInt(part[1]));
        }
    }

    private static String key(int goal) {
        return "demo/" + goal;
    }

    private static void give(ServerPlayer player, Item item, int count) {
        for (int left = count; left > 0; left -= item.getDefaultMaxStackSize()) {
            ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }
}
