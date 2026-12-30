package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortBlock;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** What moves on a machine at work, seen from where a player stands: the Smelter's smoke, the belt of the item input port; and what the sign over a machine costs. */
public final class MachineLifeScene {
    public static final String SCENE = "machine_life";
    private static final long NOON = 6_000;
    private static final long MIDNIGHT = 18_000;
    private static final double EYE = 1.62;
    /** Beyond the render distance of the other shots. */
    private static final int APART = 160;
    /** The column of smoke is as tall as it gets. */
    private static final int COLUMN_TICKS = 260;
    private static final int PORT_FRAMES = 24;
    private static final int FIELD_COLUMNS = 10;
    private static final Map<String, BlockPos> SIGNED = new HashMap<>();

    private MachineLifeScene() {
    }

    /** The controller whose sign this shot shows, null for a shot without one. */
    public static BlockPos signed(Shot shot) {
        return SIGNED.get(shot.name());
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos ground) {
        List<Shot> shots = new ArrayList<>(smoke(level, player, ground));
        shots.addAll(port(level, player, ground.south(2 * APART)));
        shots.addAll(signs(level, player, ground.south(4 * APART)));
        return shots;
    }

    private static List<Shot> smoke(ServerLevel level, ServerPlayer player, BlockPos ground) {
        BlockPos controller = ground.above(2);
        MultiblockMachineBlockEntity smelter = MachineModelsScene.formed(level, player, controller, ModBlocks.SMELTER_CONTROLLER.get());
        Vec3 floor = Vec3.atBottomCenterOf(controller.north().below());
        Vec3 mouth = smelter.modelPoint(17, 48.5, -17);
        List<Shot> shots = new ArrayList<>();
        shots.add(shot("smoke_idle_12", floor.add(5, EYE, 11), floor.add(0, 4, 0), NOON, ignored -> true));
        shots.add(settled(level, "smoke_12", floor.add(5, EYE, 11), floor.add(0, 4, 0), NOON, ignored -> MachineModelsScene.run(smelter, true)));
        shots.add(settled(level, "smoke_40", floor.add(16, EYE, 36.6), floor.add(0, 4, 0), NOON, ignored -> { }));
        shots.add(settled(level, "smoke_beside", mouth.add(1.6, EYE - 3, -1.2), floor.add(0, 1.4, 0), NOON, ignored -> { }));
        shots.add(settled(level, "smoke_front", floor.add(0, EYE, 4), floor.add(0, 1.4, 0), NOON, ignored -> { }));
        shots.add(settled(level, "smoke_on_top", floor.add(-0.4, 3 + EYE, 0.6), mouth.add(2, 1, -3), NOON, ignored -> { }));
        shots.add(settled(level, "smoke_night_12", floor.add(5, EYE, 11), floor.add(0, 4, 0), MIDNIGHT, ignored -> { }));

        BlockPos row = ground.offset(APART, 0, 0);
        List<MultiblockMachineBlockEntity> ten = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(MachineModelsScene.formed(level, player, row.offset(6 * (i % 5) - 12, 2, -7 * (i / 5)), ModBlocks.SMELTER_CONTROLLER.get()));
        }
        Vec3 middle = Vec3.atBottomCenterOf(row.offset(0, 1, -3));
        shots.add(shot("smoke_ten_idle" + Shot.FPS_SUFFIX, middle.add(0, EYE, 16), middle.add(0, 4, 0), NOON, ignored -> true));
        shots.add(settled(level, "smoke_ten_working" + Shot.FPS_SUFFIX, middle.add(0, EYE, 16), middle.add(0, 4, 0), NOON,
                ignored -> ten.forEach(machine -> MachineModelsScene.run(machine, true))));
        return shots;
    }

    /** A port at rest beside one at work in the same wall, then the port of an Alloy Furnace before and during its work. */
    private static List<Shot> port(ServerLevel level, ServerPlayer player, BlockPos ground) {
        MachineModelsScene.pave(level, ground);
        for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-3, 1, 0), ground.offset(3, 3, 0))) {
            level.setBlock(pos, Blocks.BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos rest = ground.offset(-1, 2, 0);
        BlockState port = PortBlock.of(PortKind.ITEM_INPUT, Direction.SOUTH);
        level.setBlock(rest, port, Block.UPDATE_CLIENTS);
        level.setBlock(rest.east(2), port.setValue(PortBlock.WORKING, true), Block.UPDATE_CLIENTS);
        Vec3 between = Vec3.atCenterOf(rest.east());
        Vec3 front = between.add(0, 0, 0.5);
        List<Shot> shots = new ArrayList<>();
        shots.add(frames("port_pair_5", front.add(0, 0.12, 5), between, ignored -> true));
        shots.add(frames("port_pair_2", front.add(0, 0.4, 2), between, ignored -> true));
        shots.addAll(SceneBuilder.furnacePort(level, player, ground.offset(APART, 0, 0), "port_furnace_idle", false, 5, PORT_FRAMES));
        shots.addAll(SceneBuilder.furnacePort(level, player, ground.offset(2 * APART, 0, 0), "port_furnace_working", true, 5, PORT_FRAMES));
        return shots;
    }

    /** Fields of unfinished machines in one view, each timed without a sign then with it: only the machine last looked at has one. */
    private static List<Shot> signs(ServerLevel level, ServerPlayer player, BlockPos ground) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WRENCH.get()));
        List<Shot> shots = new ArrayList<>();
        int site = 0;
        for (int count : new int[]{0, 10, 50}) {
            BlockPos corner = ground.offset(APART * site++, 0, 0);
            for (int i = 0; i < count; i++) {
                SceneBuilder.place(level, corner.offset(3 * (i % FIELD_COLUMNS) - 13, 1, -4 * (i / FIELD_COLUMNS)), ModBlocks.ASSEMBLER_CONTROLLER.get(), Direction.SOUTH);
            }
            Vec3 eye = Vec3.atBottomCenterOf(corner).add(0, 1 + EYE, 6);
            for (boolean isShown : count == 0 ? new boolean[]{false} : new boolean[]{false, true, false, true}) {
                String name = "signs_" + count + (isShown ? "_shown_" : "_hidden_") + shots.size() + Shot.FPS_SUFFIX;
                if (isShown) {
                    SIGNED.put(name, corner.offset(-1, 1, 0));
                }
                shots.add(new Shot(name, eye, Vec3.atBottomCenterOf(corner).add(0, 2, 0), Optional.empty(), ignored -> true, at(NOON), true));
            }
        }
        return shots;
    }

    private static Consumer<MinecraftServer> at(long time) {
        return server -> server.overworld().setDayTime(time);
    }

    private static Shot shot(String name, Vec3 eye, Vec3 target, long time, Predicate<MinecraftServer> ready) {
        return new Shot(name, eye, target, Optional.empty(), ready, at(time), false);
    }

    private static Shot frames(String name, Vec3 eye, Vec3 target, Predicate<MinecraftServer> ready) {
        return new Shot(name, eye, target, Optional.empty(), ready, at(NOON), false, PORT_FRAMES);
    }

    /** Taken once the player has stood there as long as a column of smoke takes to rise. */
    private static Shot settled(ServerLevel level, String name, Vec3 eye, Vec3 target, long time, Consumer<MinecraftServer> before) {
        AtomicLong from = new AtomicLong();
        return new Shot(name, eye, target, Optional.empty(), ignored -> level.getGameTime() - from.get() >= COLUMN_TICKS, server -> {
            server.overworld().setDayTime(time);
            before.accept(server);
            from.set(level.getGameTime());
        }, false);
    }
}
