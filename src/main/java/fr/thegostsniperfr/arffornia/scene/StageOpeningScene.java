package fr.thegostsniperfr.arffornia.scene;

import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.progression.PlacedElevators;
import fr.thegostsniperfr.arffornia.progression.ProgressionModel;
import fr.thegostsniperfr.arffornia.progression.ProgressionModels;
import fr.thegostsniperfr.arffornia.progression.ProgressionSnapshot;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.scene.SceneBuilder.Shot;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What a team sees at the end of its first stage: a goal sent from a site without a rocket, the crane at work on the
 * next one, and the flight of the stage that opens. Films start with what they show, in {@link Shot#ready}.
 */
public final class StageOpeningScene {
    public static final String SCENE = "stage_opening";
    private static final int NOON = 5000, NIGHT = 18000, GOALS_OF_A_STAGE = 12;
    /** A frame is two ticks: the whole pallet shot, then the crane's trip, the countdown and the climb. */
    private static final int SHOT_FRAMES = 95, FLIGHT_FRAMES = 420;

    private StageOpeningScene() {
    }

    static List<Shot> build(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos post = base.offset(0, 0, 9);
        level.setDayTime(NOON);
        ElevatorScene.place(level, player, post, Direction.SOUTH, ElevatorPhases.FOUNDATION);
        MinecraftServer server = level.getServer();
        PlacedElevators.get(server).add(elevator(server, post).getLinkedProgressionId(), GlobalPos.of(level.dimension(), post));
        for (int stage = 2; stage <= 4; stage++) {
            for (int goal = 0; goal < GOALS_OF_A_STAGE; goal++) {
                ProgressionBackends.fake().putModelMilestone("scene/stage" + stage + "_" + goal, stage);
            }
        }
        goal(server, post, "Scene goal 1", 1);
        return List.of(
                screen(post, "1_small_shot_screen", at -> {
                    // This card waits behind the screen, and is out of date once the goal below is on the quay.
                    PacketDistributor.sendToPlayer(at.getPlayerList().getPlayers().getFirst(), new ClientboundSiteNoticePacket(ElevatorPhases.FOUNDATION, 0, false));
                    give(at, post);
                }),
                film(base, "2_small_shot", SHOT_FRAMES, new Vec3(0.5, 1.7, 33), new Vec3(0.5, 11, 14), at -> {
                    elevator(at, post).launch(at.getPlayerList().getPlayers().getFirst());
                    return true;
                }),
                screen(post, "3_crane_screen", at -> {
                    elevator(at, post).assumeBuilt(ElevatorPhases.LAST);
                    goal(at, post, "Scene goal 2", 1);
                    give(at, post);
                }),
                film(base, "4_flight", FLIGHT_FRAMES, new Vec3(17, 1.7, 45), new Vec3(0, 25, 0), at -> {
                    elevator(at, post).pad().bringModule(1, "arffornia:seed_core");
                    noGoal(at, post);
                    open(at, post, 2);
                    return true;
                }),
                film(base, "5_night_flight", FLIGHT_FRAMES, new Vec3(17, 1.7, 45), new Vec3(0, 25, 0), at -> {
                    at.overworld().setDayTime(NIGHT);
                    elevator(at, post).pad().setShow(null);
                    elevator(at, post).resize(1);
                    elevator(at, post).pad().bringModule(2, "arffornia:seed_core");
                    goal(at, post, "Scene goal 3", 2);
                    give(at, post);
                    open(at, post, 3);
                    return true;
                }),
                film(base, "6_away", 1, new Vec3(60, 1.7, 80), new Vec3(90, 2, 120), new Predicate<>() {
                    private int asked;

                    @Override
                    public boolean test(MinecraftServer at) {
                        if (asked == 0) {
                            PlacedElevators.get(at).remove(GlobalPos.of(at.overworld().dimension(), post));
                            at.overworld().setDayTime(NOON);
                            goal(at, post, "Scene goal 4", 3);
                            open(at, post, 4);
                        }
                        return ++asked > 40;
                    }
                }));
    }

    private static SpaceElevatorBlockEntity elevator(MinecraftServer server, BlockPos post) {
        return (SpaceElevatorBlockEntity) server.overworld().getBlockEntity(post);
    }

    private static Shot film(BlockPos base, String name, int frames, Vec3 eye, Vec3 target, Predicate<MinecraftServer> begins) {
        Vec3 foot = Vec3.atLowerCornerOf(base);
        return new Shot(SCENE + "_" + name, foot.add(eye), foot.add(target), Optional.empty(), begins, server -> { }, true, frames);
    }

    private static Shot screen(BlockPos post, String name, Consumer<MinecraftServer> before) {
        Vec3 at = Vec3.atCenterOf(post);
        return new Shot(SCENE + "_" + name, at.add(0, 1.2, 3.5), at.add(0, 0.8, 0), Optional.of(post), server -> true, before, true);
    }

    private static void open(MinecraftServer server, BlockPos post, int stage) {
        ProgressionSnapshot now = Progressions.find(server, elevator(server, post).getLinkedProgressionId()).orElseThrow();
        Progressions.store(server, new ProgressionSnapshot(now.id(), now.completedMilestones(), now.currentMilestoneId(), false, now.completedKeys(), stage, now.targetKey()));
    }

    /** As usual when the module leaves: every goal of the stage is done. */
    private static void noGoal(MinecraftServer server, BlockPos post) {
        Progressions.store(server, new ProgressionSnapshot(elevator(server, post).getLinkedProgressionId(), Set.of(), null, false, Set.of(), 1, null));
        elevator(server, post).setCachedMilestoneDetails(null);
    }

    private static void goal(MinecraftServer server, BlockPos post, String name, int stage) {
        ProgressionBackends.fake().putModelMilestone(name, stage);
        ProgressionModels.apply(server, ProgressionModel.of(ProgressionBackends.fake().model(), name));
        long team = elevator(server, post).getLinkedProgressionId();
        Progressions.store(server, new ProgressionSnapshot(team, Set.of(), name.hashCode(), false, Set.of(), stage, name));
        elevator(server, post).setCachedMilestoneDetails(new ArfforniaApiDtos.MilestoneDetails(name.hashCode(), name, "Alloy Furnace", "", stage, 1, 0, List.of(), List.of(
                asks("copper_block", 4), asks("smooth_stone", 32), asks("glass", 16), asks("redstone_block", 2))));
    }

    private static ArfforniaApiDtos.MilestoneRequirement asks(String item, int count) {
        return new ArfforniaApiDtos.MilestoneRequirement("minecraft:" + item, item, count);
    }

    private static void give(MinecraftServer server, BlockPos post) {
        SpaceElevatorBlockEntity elevator = elevator(server, post);
        for (ItemStack stack : List.of(new ItemStack(Items.COPPER_BLOCK, 4), new ItemStack(Items.SMOOTH_STONE, 32), new ItemStack(Items.GLASS, 16), new ItemStack(Items.REDSTONE_BLOCK, 2))) {
            ItemHandlerHelper.insertItemStacked(elevator.itemHandler, stack, false);
        }
        elevator.refreshQuay();
    }
}
