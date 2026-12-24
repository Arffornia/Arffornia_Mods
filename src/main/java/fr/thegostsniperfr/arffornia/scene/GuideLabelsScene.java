package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockDefinitions;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** The sign over a machine being built, as a survival player sees it: every state, three distances, day and night. */
public final class GuideLabelsScene {
    private static final int APART = 40;
    private static final double EYE = 1.62;
    private static final double NEAR = 3.6;
    private static final double MIDDLE = 8;
    private static final double FAR = 14;
    private static final int NOON = 6000;
    private static final int MIDNIGHT = 18000;
    private static final Map<String, BlockPos> TRIGGERS = new HashMap<>();

    private enum State { EMPTY, HALF, WRONG, FULL }

    private GuideLabelsScene() {
    }

    /** The controller whose plan this shot shows. */
    public static BlockPos trigger(Shot shot) {
        return TRIGGERS.get(shot.name());
    }

    /** The wrench in hand, but the block to place next in the pictures that aim at its place. */
    public static int slot(Shot shot) {
        return !shot.name().endsWith("_aimed") ? 0 : shot.name().startsWith("smelter") ? 1 : 2;
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos origin) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        List<ItemStack> carried = List.of(new ItemStack(ModItems.WRENCH.get()), new ItemStack(Items.BRICKS, 12), new ItemStack(ModBlocks.MACHINE_CASING.get(), 4),
                new ItemStack(ModBlocks.ITEM_INPUT_PORT.get()), new ItemStack(ModBlocks.ENERGY_INPUT_PORT.get()));
        for (int slot = 0; slot < carried.size(); slot++) {
            player.getInventory().setItem(slot, carried.get(slot));
        }
        List<Shot> shots = new ArrayList<>();
        int site = 0;
        for (String machine : List.of("smelter", "assembler")) {
            Block controller = machine.equals("smelter") ? ModBlocks.SMELTER_CONTROLLER.get() : ModBlocks.ASSEMBLER_CONTROLLER.get();
            for (State state : State.values()) {
                Site built = site(level, origin.offset(APART * site++, 0, 0), controller, state);
                String name = machine + "_" + state.name().toLowerCase(java.util.Locale.ROOT);
                shots.add(built.shot(name + "_day_near", NEAR, NOON));
                if (state == State.HALF) {
                    shots.add(built.shot(name + "_day_middle", MIDDLE, NOON));
                    shots.add(built.shot(name + "_day_far", FAR, NOON));
                    shots.add(built.shot(name + "_night_near", NEAR, MIDNIGHT));
                    shots.add(built.shot(name + "_night_middle", MIDDLE, MIDNIGHT));
                    shots.add(built.shot(name + "_night_far", FAR, MIDNIGHT));
                    shots.add(built.aimed(name + "_aimed"));
                }
                if (state == State.WRONG) {
                    shots.add(built.shot(name + "_day_far", FAR, NOON));
                }
                if (state == State.FULL) {
                    shots.add(built.shot(name + "_night_near", NEAR, MIDNIGHT));
                    shots.add(built.shot(machine + "_formed_day_near", NEAR, NOON, () -> SceneBuilder.form(level, player, built.trigger)));
                }
            }
        }
        BlockPos hole = origin.offset(APART * site++, -1, 0);
        SceneBuilder.place(level, hole.above(), ModBlocks.SMELTER_CONTROLLER.get(), Direction.SOUTH);
        shots.add(new Site(level, hole.above(), new AABB(hole.above()).inflate(1, 0, 0).expandTowards(0, 1, -2)).shot("smelter_buried_day_near", NEAR, NOON));
        Site tank = site(level, origin.offset(APART * site, 0, 0), ModBlocks.SETTLING_TANK_CONTROLLER.get(), State.EMPTY);
        shots.add(tank.shot("settling_tank_empty_day_near", NEAR, NOON));
        return shots;
    }

    private static Site site(ServerLevel level, BlockPos ground, Block controller, State state) {
        var shape = MultiblockDefinitions.forTrigger(level, controller).orElseThrow().shape();
        SceneBuilder.place(level, ground, controller, Direction.SOUTH);
        int below = ground.getY() - shape.missing(level, ground, Direction.SOUTH).stream().mapToInt(block -> block.pos().getY()).min().orElse(ground.getY());
        level.setBlockAndUpdate(ground, Blocks.AIR.defaultBlockState());
        BlockPos trigger = ground.above(Math.max(0, below));
        SceneBuilder.place(level, trigger, controller, Direction.SOUTH);
        List<BlockPlacement> plan = shape.missing(level, trigger, Direction.SOUTH);
        AABB bounds = new AABB(trigger);
        for (BlockPlacement block : plan) {
            bounds = bounds.minmax(new AABB(block.pos()));
        }
        BlockPos wrong = plan.stream().map(BlockPlacement::pos).filter(pos -> pos.getY() == ground.getY() + 1 && pos.getZ() == trigger.getZ())
                .max(java.util.Comparator.comparingInt(BlockPos::getX)).orElseThrow();
        for (BlockPlacement block : plan) {
            int layer = block.pos().getY() - ground.getY();
            boolean isPlaced = state == State.FULL || state != State.EMPTY && (layer == 0 || layer == 1 && block.pos().getZ() == trigger.getZ());
            if (isPlaced) {
                level.setBlockAndUpdate(block.pos(), state == State.WRONG && block.pos().equals(wrong) ? Blocks.DIRT.defaultBlockState() : block.state());
            }
        }
        return new Site(level, trigger, bounds);
    }

    private record Site(ServerLevel level, BlockPos trigger, AABB bounds) {
        Shot shot(String name, double away, int time) {
            return shot(name, away, time, () -> {
            });
        }

        Shot shot(String name, double away, int time, Runnable before) {
            Vec3 floor = new Vec3(bounds.getCenter().x, bounds.minY, bounds.getCenter().z);
            double turn = Math.toRadians(24);
            double distance = away + Math.max(bounds.getXsize() / 4, bounds.getZsize() / 2);
            Vec3 eye = floor.add(Math.sin(turn) * distance, EYE, Math.cos(turn) * distance);
            return shot(name, eye, floor.add(0, 1.75, 0), time, before);
        }

        /** Looking at a free place of the lowest layer. */
        Shot aimed(String name) {
            BlockPlacement place = MultiblockDefinitions.forTrigger(level, level.getBlockState(trigger).getBlock()).orElseThrow().shape()
                    .missing(level, trigger, Direction.SOUTH).stream().min(java.util.Comparator.comparingInt((BlockPlacement block) -> block.pos().getY())
                            .thenComparingInt(block -> -block.pos().getX())).orElseThrow();
            Vec3 target = Vec3.atCenterOf(place.pos());
            return shot(name, target.add(2.6, 0.9, 1.2), target, NOON, () -> {
            });
        }

        private Shot shot(String name, Vec3 eye, Vec3 target, int time, Runnable before) {
            TRIGGERS.put(name, trigger);
            Consumer<net.minecraft.server.MinecraftServer> setup = server -> {
                level.setDayTime(time);
                before.run();
            };
            return new Shot(name, eye, target, Optional.empty(), server -> true, setup, true);
        }
    }
}
