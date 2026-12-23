package fr.thegostsniperfr.arffornia.rocket;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion.Grade;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.ToDoubleFunction;

/** {@code /arffornia rocket ...}: places the rocket, starts a flight, jumps to a moment. For operators. */
public final class RocketCommand {
    /** The moments of a flight by name, a little before what there is to see. */
    public static final Map<String, ToDoubleFunction<Grade>> MOMENTS = new LinkedHashMap<>();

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
        MOMENTS.put("refuel", Grade::refuel);
        MOMENTS.put("end", g -> g.end - 3);
    }

    private RocketCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        LiteralArgumentBuilder<CommandSourceStack> launch = Commands.literal("launch");
        for (RocketShow.Size size : RocketShow.Size.values()) {
            launch.then(Commands.literal(size.getSerializedName()).executes(c -> change(c, "launched", (show, tick) -> show.launch(size, tick))));
        }
        LiteralArgumentBuilder<CommandSourceStack> jump = Commands.literal("jump")
                .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(-60, 600))
                        .executes(c -> change(c, "jumped", (show, tick) -> show.jump(DoubleArgumentType.getDouble(c, "seconds"), tick))));
        MOMENTS.forEach((name, at) -> jump.then(Commands.literal(name)
                .executes(c -> change(c, "jumped", (show, tick) -> show.jump(at.applyAsDouble(show.size().grade()), tick)))));
        return Commands.literal("rocket").requires(source -> source.hasPermission(2))
                .then(Commands.literal("place").executes(RocketCommand::place))
                .then(Commands.literal("remove").executes(RocketCommand::remove))
                .then(launch).then(jump)
                .then(Commands.literal("hold").executes(c -> change(c, "held", RocketShow::hold)))
                .then(Commands.literal("resume").executes(c -> change(c, "resumed", RocketShow::resume)))
                .then(Commands.literal("fill").then(Commands.argument("share", FloatArgumentType.floatArg(0, 1))
                        .executes(c -> change(c, "filled", (show, tick) -> new RocketShow(show.base(), show.size(), show.leverTick(),
                                FloatArgumentType.getFloat(c, "share"), show.holding(), show.held())))));
    }

    private static int place(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        BlockPos base = BlockPos.containing(context.getSource().getPosition());
        RocketShows.set(level, Optional.of(RocketShow.placed(base)));
        return say(context, "placed");
    }

    private static int remove(CommandContext<CommandSourceStack> context) {
        RocketShows.set(context.getSource().getLevel(), Optional.empty());
        return say(context, "removed");
    }

    private static int change(CommandContext<CommandSourceStack> context, String done, BiFunction<RocketShow, Long, RocketShow> to) {
        ServerLevel level = context.getSource().getLevel();
        Optional<RocketShow> show = RocketShows.get(level);
        if (show.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("command.arffornia.rocket.none"));
            return 0;
        }
        RocketShows.set(level, Optional.of(to.apply(show.get(), level.getGameTime())));
        return say(context, done);
    }

    private static int say(CommandContext<CommandSourceStack> context, String key) {
        context.getSource().sendSuccess(() -> Component.translatable("command.arffornia.rocket." + key), true);
        return 1;
    }
}
