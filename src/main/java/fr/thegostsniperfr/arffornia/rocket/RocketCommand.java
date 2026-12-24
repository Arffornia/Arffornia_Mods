package fr.thegostsniperfr.arffornia.rocket;

import java.util.Comparator;
import java.util.function.BiConsumer;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorSite;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Timing;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.ToDoubleFunction;

/** {@code /arffornia rocket ...}: starts the nearest site's flight, jumps to a moment, stops the clock, changes its level. For operators. */
public final class RocketCommand {
    /** The moments of a flight by name, a little before what there is to see. */
    public static final Map<String, ToDoubleFunction<Timing>> MOMENTS = new LinkedHashMap<>();

    static {
        MOMENTS.put("load", g -> -RocketMotion.LOADING);
        MOMENTS.put("lever", g -> 0);
        MOMENTS.put("ignition", g -> g.ignition - 1);
        MOMENTS.put("liftoff", g -> g.liftoff - 1);
        MOMENTS.put("separation", g -> g.separation - 1.5);
        MOMENTS.put("booster_catch", g -> g.boosters ? g.boostersCaught - RocketMotion.WARM - 1 : g.shipCaught - 15);
        MOMENTS.put("ship_catch", g -> g.shipCaught - RocketMotion.SHIP_WARM - 1);
        MOMENTS.put("lowering", g -> g.lowering() - 1);
        MOMENTS.put("seated", g -> g.seated() - 3);
        MOMENTS.put("refuel", Timing::refuel);
        MOMENTS.put("end", g -> g.end - 3);
    }

    private static final int REACH = 200;

    private RocketCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        LiteralArgumentBuilder<CommandSourceStack> launch = Commands.literal("launch");
        for (RocketShow.Size size : RocketShow.Size.values()) {
            launch.then(Commands.literal(size.getSerializedName()).executes(c -> nearest(c, "launched", (elevator, tick) -> elevator.pad().setShow(RocketShow.at(size, elevator.level(), tick)))));
        }
        LiteralArgumentBuilder<CommandSourceStack> jump = Commands.literal("jump")
                .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(-60, 600))
                        .executes(c -> flight(c, "jumped", (show, tick) -> show.jump(DoubleArgumentType.getDouble(c, "seconds"), tick))));
        MOMENTS.forEach((name, at) -> jump.then(Commands.literal(name)
                .executes(c -> flight(c, "jumped", (show, tick) -> show.jump(at.applyAsDouble(show.timing()), tick)))));
        return Commands.literal("rocket").requires(source -> source.hasPermission(2)).then(launch).then(jump)
                .then(Commands.literal("hold").executes(c -> flight(c, "held", RocketShow::hold)))
                .then(Commands.literal("resume").executes(c -> flight(c, "resumed", RocketShow::resume)));
    }

    private static int flight(CommandContext<CommandSourceStack> context, String done, BiFunction<RocketShow, Long, RocketShow> change) {
        return nearest(context, done, (elevator, tick) -> {
            RocketShow show = elevator.pad().show();
            elevator.pad().setShow(change.apply(show != null && show.level() == elevator.level() ? show
                    : RocketShow.at(show != null ? show.size() : RocketShow.Size.GOAL, elevator.level(), tick), tick));
        });
    }

    private static int nearest(CommandContext<CommandSourceStack> context, String done, BiConsumer<SpaceElevatorBlockEntity, Long> change) {
        ServerLevel level = context.getSource().getLevel();
        BlockPos from = BlockPos.containing(context.getSource().getPosition());
        SpaceElevatorBlockEntity elevator = ElevatorSite.elevatorsNear(level, from, REACH).stream().filter(SpaceElevatorBlockEntity::isPowered)
                .min(Comparator.comparingDouble(site -> site.getBlockPos().distSqr(from))).orElse(null);
        if (elevator == null) {
            context.getSource().sendFailure(Component.translatable("command.arffornia.rocket.none"));
            return 0;
        }
        change.accept(elevator, level.getGameTime());
        elevator.flightChanged();
        context.getSource().sendSuccess(() -> Component.translatable("command.arffornia.rocket." + done), true);
        return 1;
    }
}
