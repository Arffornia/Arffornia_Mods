package fr.thegostsniperfr.arffornia.graph;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/** {@code /arffornia dump recipes [dir]}: writes the recipe graph of the running server (admins only). */
public final class DumpCommand {

    private static final String DEFAULT_DIR = "arffornia-dump";

    private DumpCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return Commands.literal("dump")
                .requires(source -> source.hasPermission(4))
                .then(Commands.literal("recipes")
                        .executes(context -> run(context.getSource(), DEFAULT_DIR))
                        .then(Commands.argument("dir", StringArgumentType.string())
                                .executes(context -> run(context.getSource(), StringArgumentType.getString(context, "dir")))));
    }

    static Optional<Path> resolveInside(Path serverDirectory, String dir) {
        // A dedicated server's directory is ".", which normalizes to the empty path: compare absolute paths.
        Path root = serverDirectory.toAbsolutePath().normalize();
        Path target = root.resolve(dir).normalize();
        return target.startsWith(root) ? Optional.of(target) : Optional.empty();
    }

    private static int run(CommandSourceStack source, String dir) {
        Optional<Path> resolved = resolveInside(source.getServer().getServerDirectory(), dir);
        if (resolved.isEmpty()) {
            source.sendFailure(Component.translatable("commands.arffornia.dump.outside_server"));
            return 0;
        }
        Path target = resolved.get();
        try {
            RecipeGraphDump.Result result = RecipeGraphDump.write(source.getServer(), target);
            source.sendSuccess(() -> Component.translatable("commands.arffornia.dump.done",
                    result.recipes(), result.items(), result.tags(), target.toString()), true);
            return result.recipes();
        } catch (IOException e) {
            source.sendFailure(Component.translatable("commands.arffornia.dump.failed", String.valueOf(e.getMessage())));
            return 0;
        }
    }
}
