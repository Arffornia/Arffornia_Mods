package fr.thegostsniperfr.arffornia.client.rocket;

import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorLayout;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.spaceelevator.Want;
import fr.thegostsniperfr.arffornia.rocket.CargoShot;
import fr.thegostsniperfr.arffornia.rocket.FarView;
import fr.thegostsniperfr.arffornia.rocket.RocketBone;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketPad;
import fr.thegostsniperfr.arffornia.rocket.RocketPose;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import fr.thegostsniperfr.arffornia.rocket.TeamColour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** One site as this client sees it now: where it stands, which way it is turned, and the pose of this frame. */
final class RocketView {
    /** Pallet units a second: quick enough to follow a player's hand, slow enough to be seen sliding out. */
    private static final float SHARE_SPEED = 0.6F;
    /** The controller's block in the model, whose origin is the rocket's axis on the ground. */
    private static final double POST_X = 0.5, POST_Z = 9.5;

    /** By build step: how long its part of the site takes to come up, and from how deep. */
    private static final double[] RISE_SECONDS = {0, 3, 6, 6}, RISE_BLOCKS = {0, 5, 80, 60};

    final RocketPose pose = new RocketPose();
    final RocketHearing hearing = new RocketHearing();
    final RocketLights lights = new RocketLights();
    final QuayGoods goods = new QuayGoods();
    final Matrix4f matrix = new Matrix4f();
    final BlockPos post;
    /** The rocket's axis on the ground, in the world. */
    final Vec3 centre;
    final float yaw;
    private final double sin;
    private final double cos;
    private final float[] shares = new float[RocketSite.STANDS.size()];
    private final float[] targets = new float[RocketSite.STANDS.size()];
    RocketMotion.Timing timing = RocketMotion.Grade.ORDINARY.at(0);
    double seconds;
    int phase;
    TeamColour colour = TeamColour.ORANGE;
    /** Seconds since the last build step this player saw finished. */
    private double sinceBuilt = Double.POSITIVE_INFINITY;
    @Nullable
    private RocketMotion.Timing cuesOf;
    private List<RocketCues.Cue> cues = List.of();
    /** What left the quay of a site without a rocket, and when; null once it is over. */
    @Nullable
    private List<ItemStack> cargo;
    double sinceCargo;
    /** Up to when the smoke and sounds of that were made. */
    double playedCargo;
    /** The lever was pulled, even if the crane still works. */
    private boolean isCommitted;
    /** Only what flies is drawn: this client does not have the site. */
    boolean isFar;
    /** Blocks above the ground: no smoke under the first, all of it over the second. */
    float smokeFrom = -2000, smokeWhole = -1000;
    /** The flight is a stage's: it takes the module up, and the goal stays on the quay. */
    boolean carriesModule;

    RocketView(BlockPos controller, Direction facing) {
        post = controller;
        yaw = facing.toYRot();
        sin = Math.round(Math.sin(yaw * Mth.DEG_TO_RAD));
        cos = Math.round(Math.cos(yaw * Mth.DEG_TO_RAD));
        centre = Vec3.atBottomCenterOf(controller).add(turn(-POST_X, 0, -POST_Z));
    }

    private Vec3 turn(double x, double y, double z) {
        return new Vec3(x * cos - z * sin, y, x * sin + z * cos);
    }

    Vec3 toWorld(double x, double y, double z) {
        return centre.add(turn(x, y, z));
    }

    Vec3 toModel(Vec3 world) {
        return directionToModel(world.x - centre.x, world.y - centre.y, world.z - centre.z);
    }

    Vec3 directionToModel(double x, double y, double z) {
        return new Vec3(x * cos + z * sin, y, z * cos - x * sin);
    }

    RocketSite.Level level() {
        return timing.level;
    }

    /** A build step just ended: its part of the site comes up out of the ground. */
    void built() {
        sinceBuilt = 0;
    }

    boolean isRising() {
        return sinceBuilt < RISE_SECONDS[Math.min(phase, RISE_SECONDS.length - 1)];
    }

    /** How far under its place the last step built still is, in blocks. */
    float sunk() {
        if (!isRising()) {
            return 0;
        }
        double left = 1 - sinceBuilt / RISE_SECONDS[phase];
        return (float) (RISE_BLOCKS[phase] * left * left);
    }

    boolean flying() {
        return seconds >= 0 && seconds < timing.end;
    }

    /** From the lever to the end of the flight, the wait for the crane included. */
    boolean launching() {
        return isCommitted || flying();
    }

    /** Works out this frame's moment once, before anything asks for it. */
    void moment(SpaceElevatorBlockEntity elevator, double tick, double clock, float elapsed) {
        RocketPad.Moment now = elevator.pad().moment(tick);
        timing = now.timing();
        seconds = now.seconds();
        isCommitted = elevator.pad().isBusy((long) tick);
        carriesModule = !elevator.pad().aboard().isEmpty();
        sinceBuilt += elapsed;
        if (phase > 0 && elevator.builtPhase() > phase) {
            built();
        }
        phase = elevator.builtPhase();
        colour = elevator.colour();
        fill(elevator.wants());
        if (!isCommitted || seconds >= 0) {
            // Between the lever and the launch the crane still loads what was handed in; the wants are the next goal's by then.
            goods.set(elevator.wants(), level().stands());
        } else if (!elevator.pad().aboard().isEmpty()) {
            goods.put(items(elevator.pad().aboard()), level().stands());
        }
        for (int i = 0; i < shares.length; i++) {
            shares[i] = targets[i] < shares[i] ? targets[i] : Math.min(targets[i], shares[i] + elapsed * SHARE_SPEED);
        }
        RocketMotion.pose(pose, timing, seconds, shares, clock);
        if (cargo != null) {
            sinceCargo += elapsed;
            if (phase >= ElevatorPhases.LAST || sinceCargo >= CargoShot.end(level().stands().size())) {
                cargo = null;
            } else {
                goods.put(cargo, level().stands());
                CargoShot.pose(pose, level().stands(), sinceCargo);
            }
        }
    }

    /** The pallets of a site without a rocket leave with {@code goods}. */
    void shoot(List<ItemStack> goods) {
        cargo = goods;
        sinceCargo = 0;
    }

    boolean isShooting() {
        return cargo != null;
    }

    private static List<ItemStack> items(List<String> ids) {
        return ids.stream().map(SpaceElevatorBlockEntity::requiredItem).filter(Objects::nonNull).map(ItemStack::new).toList();
    }

    /** The sounds of this flight, worked out once for each kind of flight. */
    List<RocketCues.Cue> cues() {
        if (cuesOf != timing) {
            cuesOf = timing;
            cues = RocketCues.of(timing);
        }
        return cues;
    }

    /** A moment without a site behind it, for the benchmark. */
    void moment(RocketShow show, double clock) {
        timing = show.timing();
        seconds = show.seconds(0);
        phase = ElevatorPhases.LAST;
        Arrays.fill(shares, 0.4F);
        RocketMotion.pose(pose, timing, seconds, shares, clock);
    }

    /** The moment of a flight whose site this client does not have. */
    void fromAfar(RocketShow show, TeamColour worn, double tick, double clock, Vec3 eye) {
        isFar = true;
        double distance = Math.hypot(centre.x - eye.x, centre.z - eye.z);
        smokeFrom = FarView.smokeFrom(eye.y - centre.y, distance);
        smokeWhole = FarView.smokeWhole(eye.y - centre.y, distance);
        timing = show.timing();
        seconds = show.seconds(tick);
        phase = ElevatorPhases.LAST;
        colour = worn;
        RocketMotion.pose(pose, timing, seconds, shares, clock);
        if (!timing.boosters) {
            // They stay on the tower, which is not drawn.
            pose.hide(RocketBone.BOOSTER_L);
            pose.hide(RocketBone.BOOSTER_R);
        }
    }

    /** A stand shows the share it holds of all it asks for. */
    private void fill(List<Want> wants) {
        List<Integer> stands = level().stands();
        for (int i = 0; i < stands.size(); i++) {
            targets[stands.get(i)] = (float) ElevatorLayout.ofStand(wants, i, stands.size()).stream().mapToDouble(want -> (double) want.given() / want.asked()).average().orElse(0);
        }
    }
}
