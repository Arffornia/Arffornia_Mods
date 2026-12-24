package fr.thegostsniperfr.arffornia.block.spaceelevator;

import fr.thegostsniperfr.arffornia.rocket.RocketSite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where the parts of the site stand around its controller, in local coordinates: {@code x} to the controller's right,
 * {@code y} up, {@code z} away from the front. The controller is the launch post, in the middle of the quay; the
 * rocket stands behind it. The cells come from the model ({@link RocketSite}); each level of the site has its own.
 */
public final class ElevatorLayout {
    /** From the rocket's axis to the launch post, and how far a stand goes from its middle and up. */
    private static final double FRONT = 9.5, STAND_REACH = 3;
    private static final int STAND_TOP = 4;

    /** The model block the controller stands in; its own middle is where four blocks meet. */
    private static final int POST_Z = 9;

    /** @param solid which eighths are solid, bit x + 2y + 4z in model axes; 0 is a film on the ground, only cleared */
    public record Cell(BlockPos local, int solid, PartLook look) {
        public boolean isPart() {
            return solid != 0;
        }
    }

    /** One size of site: its cells by build phase, its box, its ports. */
    private record Plan(List<List<Cell>> phases, Map<BlockPos, Integer> phaseAt, Map<BlockPos, Integer> partAt, Map<BlockPos, RocketSite.Port> ports, BlockPos low, BlockPos high) {
    }

    private static final List<Plan> PLANS = RocketSite.LEVELS.stream().map(level -> plan(level.index())).toList();
    /** How far from its controller a site reaches, horizontally. */
    public static final int REACH = PLANS.stream().flatMap(plan -> Stream.of(plan.low(), plan.high()))
            .mapToInt(corner -> Math.max(Math.abs(corner.getX()), Math.abs(corner.getZ()))).max().orElseThrow();

    private ElevatorLayout() {
    }

    private static Plan plan(int level) {
        List<List<Cell>> phases = new ArrayList<>();
        for (int phase = ElevatorPhases.KIT; phase <= ElevatorPhases.LAST; phase++) {
            phases.add(new ArrayList<>());
        }
        Map<BlockPos, RocketSite.Port> ports = new HashMap<>();
        for (RocketSite.Port port : RocketSite.ports(level)) {
            BlockPos at = new BlockPos(-port.x(), port.y(), POST_Z - port.z());
            ports.put(at, port);
            phases.get(ElevatorPhases.FOUNDATION).add(new Cell(at, 255, PartLook.PORT));
        }
        for (RocketSite.Cell cell : RocketSite.cells(level)) {
            phases.get(cell.step()).add(new Cell(new BlockPos(-cell.x(), cell.y(), POST_Z - cell.z()), cell.solid(),
                    cell.isHull() ? PartLook.HULL : cell.step() == ElevatorPhases.FOUNDATION ? PartLook.SMOOTH_STONE : PartLook.IRON));
        }
        Map<BlockPos, Integer> phaseAt = new HashMap<>(), partAt = new HashMap<>();
        BlockPos.MutableBlockPos low = new BlockPos.MutableBlockPos(), high = new BlockPos.MutableBlockPos();
        for (int phase = ElevatorPhases.FOUNDATION; phase <= ElevatorPhases.LAST; phase++) {
            for (Cell cell : phases.get(phase)) {
                BlockPos at = cell.local();
                phaseAt.put(at, phase);
                if (cell.isPart()) {
                    partAt.put(at, phase);
                }
                low.set(Math.min(low.getX(), at.getX()), 0, Math.min(low.getZ(), at.getZ()));
                high.set(Math.max(high.getX(), at.getX()), Math.max(high.getY(), at.getY()), Math.max(high.getZ(), at.getZ()));
            }
        }
        return new Plan(phases.stream().map(List::copyOf).toList(), Map.copyOf(phaseAt), Map.copyOf(partAt), Map.copyOf(ports), low.immutable(), high.immutable());
    }

    /** The cells {@code phase} adds to a new site; empty for the kit. */
    public static List<Cell> cells(int phase) {
        return cells(0, phase);
    }

    public static List<Cell> cells(int level, int phase) {
        return PLANS.get(level).phases().get(phase);
    }

    /** Every cell of the finished site at its first level, phase by phase. */
    public static List<Cell> all() {
        return upTo(0, ElevatorPhases.LAST);
    }

    /** Every cell standing at {@code level} once {@code phase} is built. */
    public static List<Cell> upTo(int level, int phase) {
        return PLANS.get(level).phases().subList(0, phase + 1).stream().flatMap(List::stream).toList();
    }

    /** Whether the site of {@code level}, built up to {@code phase}, has a cell at {@code local}. */
    public static boolean isCell(int level, int phase, BlockPos local) {
        Integer raisedBy = PLANS.get(level).phaseAt().get(local);
        return raisedBy != null && raisedBy <= phase;
    }

    /** The same for a cell that is a block, not only paint on the ground. */
    public static boolean isPart(int level, int phase, BlockPos local) {
        Integer raisedBy = PLANS.get(level).partAt().get(local);
        return raisedBy != null && raisedBy <= phase;
    }

    /** The quay ports of a level: where hoppers, funnels and pipes deliver what the goal asks. */
    public static List<BlockPos> itemPorts(int level) {
        return PLANS.get(level).ports().entrySet().stream().filter(port -> isStand(port.getValue())).map(Map.Entry::getKey).sorted().toList();
    }

    public static boolean isItemPort(int level, BlockPos local) {
        RocketSite.Port port = PLANS.get(level).ports().get(local);
        return port != null && isStand(port);
    }

    /** Which way the quay port at {@code local} opens when the controller faces {@code facing}; the model faces south. */
    public static Optional<Direction> portFront(int level, BlockPos local, Direction facing) {
        return isItemPort(level, local) ? Optional.of(Direction.from2DDataValue(PLANS.get(level).ports().get(local).front().get2DDataValue() + facing.get2DDataValue())) : Optional.empty();
    }

    /**
     * The port of the stand {@code local} belongs to: the port, what surrounds it, the pallet and the board. A bollard
     * beside a port covers half of its face, so a hand anywhere on the stand means its port.
     */
    public static Optional<BlockPos> standPort(int level, BlockPos local) {
        return itemPorts(level).stream().filter(port -> {
            RocketSite.Stand stand = RocketSite.STANDS.get(PLANS.get(level).ports().get(port).name().charAt(0) - '0');
            double middleX = -stand.x() / 16, middleZ = -stand.z() / 16 + FRONT;
            return local.getY() <= STAND_TOP && (isWithin(local, port.getX(), port.getZ(), 1) || isWithin(local, middleX, middleZ, STAND_REACH));
        }).min(Comparator.comparingDouble(port -> port.distSqr(local)));
    }

    private static boolean isWithin(BlockPos local, double x, double z, double reach) {
        return Math.abs(local.getX() - x) <= reach && Math.abs(local.getZ() - z) <= reach;
    }

    private static boolean isStand(RocketSite.Port port) {
        return Character.isDigit(port.name().charAt(0));
    }

    /**
     * What the stand at {@code place} of {@code stands} shows: wants go round the stands, and a stand left without one helps
     * with another's, so that none waits empty or shows something nobody brought.
     */
    public static <T> List<T> ofStand(List<T> wants, int place, int stands) {
        if (wants.isEmpty()) {
            return List.of();
        }
        return place >= wants.size() ? List.of(wants.get(place % wants.size()))
                : IntStream.iterate(place, i -> i < wants.size(), i -> i + stands).mapToObj(wants::get).toList();
    }

    /** The block above the controller, placed with it. */
    public static BlockPos consoleLocal() {
        return new BlockPos(0, 1, 0);
    }

    public static BlockPos toWorld(BlockPos controller, Direction facing, BlockPos local) {
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        return controller.relative(right, local.getX()).above(local.getY()).relative(back, local.getZ());
    }

    public static BlockPos toLocal(BlockPos controller, Direction facing, BlockPos world) {
        BlockPos d = world.subtract(controller);
        Direction back = facing.getOpposite();
        Direction right = facing.getClockWise();
        int x = d.getX() * right.getStepX() + d.getZ() * right.getStepZ();
        int z = d.getX() * back.getStepX() + d.getZ() * back.getStepZ();
        return new BlockPos(x, d.getY(), z);
    }

    /** The world box of the finished site of {@code level}. */
    public static BoundingBox footprint(BlockPos controller, Direction facing, int level) {
        Plan plan = PLANS.get(level);
        return BoundingBox.fromCorners(toWorld(controller, facing, plan.low()), toWorld(controller, facing, plan.high()));
    }

    /** {@code solid}'s eighths as they stand in the world when the controller faces {@code facing}; the model faces south. */
    public static int turned(int solid, Direction facing) {
        int quarters = switch (facing) {
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
        int turned = solid;
        for (int i = 0; i < quarters; i++) {
            int next = 0;
            for (int bit = 0; bit < 8; bit++) {
                int x = bit & 1, y = bit >> 1 & 1, z = bit >> 2;
                // A quarter turn from south to west: what was in front goes to the west, what was east to the front.
                if ((turned & 1 << bit) != 0) {
                    next |= 1 << (1 - z + 2 * y + 4 * x);
                }
            }
            turned = next;
        }
        return turned;
    }
}
