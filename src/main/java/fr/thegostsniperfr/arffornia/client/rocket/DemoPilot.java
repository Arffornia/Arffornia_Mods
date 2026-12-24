package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.compat.create.QuayLine;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.scene.RocketDemo;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * {@code make rocket-demo-check}: plays {@link RocketDemo} from the kit to the bigger site with the player's own clicks,
 * and takes a picture of each step, then of the flight that shows the boosters. Moving about is a teleport. A step that never ends stops the run with an error.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class DemoPilot {
    private static final boolean IS_ON = Boolean.getBoolean("arffornia.scene.pilot");
    private static final long STEP_MS = 420_000;
    private static final int REST = 25, MOVE = 10, NETHER_ROOF = 128, FILM_TICKS = 10;
    private static final String GUI = "gui.arffornia.space_elevator.";

    /**
     * @param shot whether a picture is taken once {@code until} holds
     * @param film whether one is taken every {@link #FILM_TICKS} until then
     */
    private record Step(String name, Runnable act, BooleanSupplier until, boolean shot, boolean film) {
    }

    private static final List<Step> steps = new ArrayList<>();
    private static int next, ticks;
    private static long since;
    private static boolean acted;
    /** The server ignores a click until the client confirmed where it was moved to. */
    @Nullable
    private static Runnable afterMove;

    private DemoPilot() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!IS_ON || mc.player == null || mc.getSingleplayerServer() == null || !RocketDemo.isReady()) {
            return;
        }
        if (steps.isEmpty()) {
            write();
            since = Util.getMillis();
        }
        try {
            advance(mc);
        } catch (Exception e) {
            Arffornia.LOGGER.error("Demo pilot failed at {}, {}", steps.get(next).name(), RocketDemo.describe(mc.getSingleplayerServer()), e);
            shoot(mc, "failed");
            Runtime.getRuntime().halt(1);
        }
    }

    private static void advance(Minecraft mc) {
        Step step = steps.get(next);
        if (!acted) {
            step.act().run();
            acted = true;
            ticks = 0;
        }
        if (Util.getMillis() - since > STEP_MS) {
            throw new IllegalStateException("never came to an end");
        }
        if (++ticks == MOVE && afterMove != null) {
            afterMove.run();
            afterMove = null;
        }
        if (step.film() && ticks % FILM_TICKS == 0) {
            shoot(mc, String.format("film_%s_%03d", step.name(), ticks / FILM_TICKS));
        }
        if (ticks < REST || !step.until().getAsBoolean()) {
            return;
        }
        Arffornia.LOGGER.info("Demo pilot: {}, {}", step.name(), RocketDemo.describe(mc.getSingleplayerServer()));
        if (step.shot()) {
            shoot(mc, String.format("%02d_%s", next, step.name()));
        }
        acted = false;
        since = Util.getMillis();
        if (++next == steps.size()) {
            Arffornia.LOGGER.info("Demo pilot done");
            Runtime.getRuntime().halt(0);
        }
    }

    private static void write() {
        Minecraft mc = Minecraft.getInstance();
        see("arrival", () -> { }, () -> ticks > 200 && mc.levelRenderer.hasRenderedAllSections());
        see("site_preview", () -> {
            hold(stack -> stack.is(ModBlocks.SPACE_ELEVATOR.get().asItem()));
            mc.player.setXRot(35);
        }, () -> true);
        run("placed", () -> use(BlockPos.containing(mc.player.position()).relative(mc.player.getDirection(), 4).below(), Direction.UP), () -> site() != null);
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            int built = phase;
            see("build_" + phase, DemoPilot::openPost, DemoPilot::isOpen);
            run("tab_" + phase, () -> { }, () -> ((SpaceElevatorScreen) mc.screen).showsBuildTab());
            run("paid_" + phase, () -> click("deposit"), () -> site().stillNeeded().isEmpty());
            film("built_" + phase, () -> {
                click("build");
                // Later: the server refuses a click from someone already out of reach.
                afterMove = () -> {
                    mc.player.closeContainer();
                    stand(-16, -14, 10);
                };
            }, () -> ticks > 100 && site().phase() == built);
            see("notice_" + phase, () -> mc.player.closeContainer(), () -> true);
            see("sign_" + phase, () -> {
                BlockPos from = site().getBlockPos().relative(site().facing(), 7);
                go(Vec3.atBottomCenterOf(from), site().facing().getOpposite().toYRot(), -8);
            }, () -> ticks > 40);
        }
        see("site", () -> stand(-16, -14, 18), mc.levelRenderer::hasRenderedAllSections);
        see("choose_first", DemoPilot::openPost, DemoPilot::isOpen);
        run("first_chosen", () -> click("target"), () -> hasTarget() && isOpen());
        see("first_goal", () -> { }, () -> true);
        film("nothing_given", () -> {
            mc.player.closeContainer();
            stand(-16, -14, 14);
        }, () -> ticks > 100);
        run("first_post_again", DemoPilot::openPost, DemoPilot::isOpen);
        run("first_paid", () -> click("deposit"), () -> true);
        see("first_paid_screen", () -> { }, () -> true);
        film("loading", () -> {
            mc.player.closeContainer();
            stand(-16, -14, 14);
        }, () -> ticks > 100);
        fly("first", false);
        fly("second", true);
        see("grown", () -> stand(-24, -24, 22), () -> site().level() == 2);
        see("grown_all", () -> { }, () -> ticks > 60 && mc.levelRenderer.hasRenderedAllSections());
        see("choose_third", DemoPilot::openPost, DemoPilot::isOpen);
        run("third_picked", () -> clickGoal(0), () -> true);
        run("third_chosen", () -> click("target"), DemoPilot::hasTarget);
        run("third_closed", () -> mc.player.closeContainer(), () -> true);
        flyBoosters();
    }

    /** While the first rocket is away: the next goal waits on the quay. */
    private static void chooseSecond() {
        Minecraft mc = Minecraft.getInstance();
        see("choose_second", DemoPilot::openPost, DemoPilot::isOpen);
        run("second_picked", () -> clickGoal(1), () -> true);
        see("second_picked_screen", () -> { }, () -> true);
        run("second_chosen", () -> click("target"), DemoPilot::hasTarget);
        run("second_closed", () -> mc.player.closeContainer(), () -> true);
        see("line", DemoPilot::besideTheLine, () -> mc.levelRenderer.hasRenderedAllSections());
        see("line_running", () -> { }, () -> ticks > 60);
    }

    /** Waits for the crane, presses Launch, then looks at the strip, the camera, and the landing. */
    private static void fly(String name, boolean opensStage) {
        Minecraft mc = Minecraft.getInstance();
        run(name + "_ready", () -> { }, DemoPilot::isLoaded);
        run(name + "_post", DemoPilot::openPost, DemoPilot::isOpen);
        run(name + "_launched", () -> click("launch"), DemoPilot::isFlying);
        see(name + "_watching", () -> { }, () -> ticks > 60 && RocketCamera.active());
        run(name + "_watching_left", RocketCamera::leave, () -> !RocketCamera.active());
        see(name + "_strip", () -> stand(-12, -20, -8), () -> ticks > 60);
        see(name + "_liftoff", () -> { }, () -> seconds() > 5);
        see(name + "_camera", RocketCamera::join, () -> ticks > 60);
        see(name + "_ascent", () -> { }, () -> seconds() > 14);
        run(name + "_camera_left", RocketCamera::leave, () -> !RocketCamera.active());
        if (opensStage) {
            see("other_world_without_a_rocket", () -> travel(Level.NETHER), () -> ticks > 100 && mc.level.dimension() == Level.NETHER && RocketClient.nearest(false) == null);
            see("back_with_the_rocket", () -> travel(Level.OVERWORLD), () -> ticks > 100 && mc.level.dimension() == Level.OVERWORLD && RocketClient.nearest(true) != null);
        }
        if (!opensStage) {
            chooseSecond();
            run("descent_begins", () -> stand(-24, -24, 22), () -> seconds() >= site().pad().show().timing().lowering() - 1);
            film("descent", () -> { }, () -> seconds() >= site().pad().show().timing().seated() + 1);
        }
        see(name + "_home", () -> { }, () -> opensStage ? site().level() == 2 : !site().pad().isBusy(player().serverLevel().getGameTime()));
    }

    /** The flight with boosters, seen by a player who leaves the camera, changes world and joins again, then the next flight. */
    private static void flyBoosters() {
        run("third_ready", () -> { }, DemoPilot::isLoaded);
        run("third_post", DemoPilot::openPost, DemoPilot::isOpen);
        run("third_launched", () -> click("launch"), DemoPilot::isFlying);
        run("third_camera", RocketCamera::join, RocketCamera::active);
        seeAt("third_separation", g -> g.separation + 0.6);
        seeAt("third_flip", g -> g.separation + 3.5);
        seeAt("third_boostback", g -> g.separation + 7);
        seeAt("third_fins", g -> g.separation + RocketMotion.UPRIGHT[1] + 1.2);
        run("third_camera_left", RocketCamera::leave, () -> !RocketCamera.active());
        see("third_from_the_ground", () -> stand(-40, 60, 40), () -> seconds() >= site().pad().show().timing().boostersCaught - 4);
        run("third_other_world", () -> travel(Level.NETHER), () -> ticks > 60 && RocketClient.nearest(false) == null);
        run("third_back", () -> travel(Level.OVERWORLD), () -> ticks > 60 && RocketClient.nearest(true) != null);
        run("third_camera_again", RocketCamera::join, RocketCamera::active);
        seeAt("third_caught", g -> g.boostersCaught + 1.5);
        seeAt("third_ship_caught", g -> g.shipCaught + 1.5);
        seeAt("third_docking", g -> RocketMotion.mix(g.hugFrom, g.hugTo, 0.6));
        seeAt("third_clamped", g -> g.hugTo + 3.5);
        seeAt("third_hands_open", g -> g.lowering() - 0.5);
        film("third_lowering", () -> { }, () -> seconds() >= site().pad().show().timing().seated());
        seeAt("third_seated", g -> g.seated() + 1.5);
        run("third_end", RocketCamera::leave, () -> !isFlying());
        see("third_rest", () -> stand(-24, -24, 22), () -> ticks > 60);
        run("fourth_launched", () -> {
            SpaceElevatorBlockEntity site = site();
            player().server.execute(() -> {
                site.pad().setShow(RocketShow.at(RocketShow.Size.GOAL, site.level(), site.getLevel().getGameTime()));
                site.flightChanged();
            });
        }, DemoPilot::isFlying);
        run("fourth_camera", RocketCamera::join, RocketCamera::active);
        seeAt("fourth_liftoff", g -> g.liftoff + 2.5);
        seeAt("fourth_separation", g -> g.separation + 0.6);
        seeAt("fourth_flip", g -> g.separation + 3.5);
    }

    private static void seeAt(String name, ToDoubleFunction<RocketMotion.Timing> moment) {
        see(name, () -> { }, () -> seconds() >= moment.applyAsDouble(site().pad().show().timing()));
    }

    /** The crane is done: the Launch button lights up. */
    private static boolean isLoaded() {
        return site().isReady() && site().pad().loadingLeft(player().serverLevel().getGameTime()) == 0;
    }

    /** The pad keeps the last flight after its end. */
    private static boolean isFlying() {
        return site().pad().isBusy(player().serverLevel().getGameTime());
    }

    private static double seconds() {
        return site().pad().moment(Minecraft.getInstance().getSingleplayerServer().overworld().getGameTime()).seconds();
    }

    private static void run(String name, Runnable act, BooleanSupplier until) {
        steps.add(new Step(name, act, until, false, false));
    }

    private static void see(String name, Runnable act, BooleanSupplier until) {
        steps.add(new Step(name, act, until, true, false));
    }

    private static void film(String name, Runnable act, BooleanSupplier until) {
        steps.add(new Step(name, act, until, false, true));
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().getFirst();
    }

    /** Read on the server's thread: a level answers null to any other. */
    private static SpaceElevatorBlockEntity site() {
        ServerPlayer player = player();
        return player.server.submit(() -> SpaceElevatorBlockEntity.loaded(player.server, Progressions.activeProgressionOf(player)).orElse(null)).join();
    }

    private static BlockPos line() {
        return RocketDemo.linesOf(site()).getFirst().chest();
    }

    private static boolean hasTarget() {
        return Progressions.find(player().server, Progressions.activeProgressionOf(player())).orElseThrow().hasOpenTarget();
    }

    private static boolean isOpen() {
        return Minecraft.getInstance().screen instanceof SpaceElevatorScreen;
    }

    private static void openPost() {
        SpaceElevatorBlockEntity site = site();
        Vec3 at = Vec3.atBottomCenterOf(site.getBlockPos().relative(site.facing(), 2));
        go(at, site.facing().getOpposite().toYRot(), 20);
        afterMove = () -> {
            if (!Minecraft.getInstance().player.isCreative()) {
                hold(ItemStack::isEmpty);
            }
            use(site.getBlockPos(), site.facing());
        };
    }

    /** From the launch post in world axes, looking at a point {@code up} above the site's middle, or at the chest of the line when negative. */
    private static void stand(int east, int south, int up) {
        SpaceElevatorBlockEntity site = site();
        Vec3 post = Vec3.atBottomCenterOf(site.getBlockPos()), at = post.add(east, 0, south);
        Vec3 aim = up < 0 ? Vec3.atCenterOf(line()) : Vec3.atBottomCenterOf(site.getBlockPos().relative(site.facing().getOpposite(), 9)).add(0, up, 0);
        lookFrom(at, aim);
    }

    /** Where the belt, the mouth it enters and the pallet are all in sight. */
    private static void besideTheLine() {
        QuayLine line = RocketDemo.linesOf(site()).getFirst();
        lookFrom(Vec3.atBottomCenterOf(line.chest().below().relative(line.out()).relative(line.drive().getOpposite(), 3)), Vec3.atCenterOf(line.port().relative(line.out())));
    }

    private static void lookFrom(Vec3 at, Vec3 aim) {
        Vec3 way = aim.subtract(at.add(0, 1.62, 0));
        go(at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
    }

    private static void go(Vec3 at, float yaw, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        mc.player.moveTo(at.x, at.y, at.z, yaw, pitch);
        ServerPlayer player = player();
        player.server.submit(() -> player.teleportTo(player.serverLevel(), at.x, at.y, at.z, yaw, pitch)).join();
    }

    /** To the same place of another world, as through a portal but in no time. */
    private static void travel(ResourceKey<Level> world) {
        ServerPlayer player = player();
        BlockPos home = player.getRespawnPosition(), at = world == Level.NETHER ? home.atY(NETHER_ROOF) : home;
        player.server.execute(() -> player.teleportTo(player.server.getLevel(world), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getRespawnAngle(), -20));
    }

    private static void hold(Predicate<ItemStack> wanted) {
        Minecraft mc = Minecraft.getInstance();
        for (int slot = 0; slot < 9; slot++) {
            if (wanted.test(mc.player.getInventory().getItem(slot))) {
                mc.player.getInventory().selected = slot;
                return;
            }
        }
        throw new IllegalStateException("not in the hotbar");
    }

    private static void use(BlockPos at, Direction face) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(face, 0.5), face, at, false));
    }

    private static void click(String key) {
        String label = Component.translatable(GUI + key).getString();
        clickWidget(label, 0, widget -> widget.getMessage().getString().equals(label));
    }

    private static void clickGoal(int row) {
        clickWidget("goal " + row, row, SpaceElevatorScreen::isGoalRow);
    }

    /** A real click in the middle of a button. */
    private static void clickWidget(String label, int index, Predicate<AbstractWidget> isWanted) {
        var screen = Minecraft.getInstance().screen;
        List<AbstractWidget> found = screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(widget -> widget.visible && widget.active && isWanted.test(widget)).toList();
        if (found.size() <= index) {
            throw new IllegalStateException("no button to press: " + label);
        }
        AbstractWidget widget = found.get(index);
        double x = widget.getX() + widget.getWidth() / 2.0, y = widget.getY() + widget.getHeight() / 2.0;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    private static void shoot(Minecraft mc, String name) {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            Path dir = Files.createDirectories(Path.of(System.getProperty("arffornia.scene.out", "build/scenes")));
            image.writeToFile(dir.resolve(name + ".png"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
