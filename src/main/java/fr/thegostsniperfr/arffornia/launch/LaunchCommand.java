package fr.thegostsniperfr.arffornia.launch;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundLiveLaunchPacket.Flight;
import fr.thegostsniperfr.arffornia.util.ServerLang;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Optional;

/**
 * {@code /arffornia launch preview <look> [near]} (op 2): plays a look in front of the operator alone, far away or 60
 * blocks ahead, also while the live launch is off.
 */
public final class LaunchCommand {
    public static final int PERMISSION = 2;
    private static final double NEAR_BLOCKS = 60;

    private LaunchCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        LiteralArgumentBuilder<CommandSourceStack> preview = Commands.literal("preview");
        for (LaunchLook look : LaunchLook.values()) {
            preview.then(Commands.literal(look.getSerializedName())
                    .executes(context -> preview(context.getSource(), look, false))
                    .then(Commands.literal("near").executes(context -> preview(context.getSource(), look, true))));
        }
        return Commands.literal("launch").requires(source -> source.hasPermission(PERMISSION)).then(preview);
    }

    private static int preview(CommandSourceStack source, LaunchLook look, boolean near) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Vec3 ahead = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(NEAR_BLOCKS));
        Component team = ServerLang.translatable("chat.arffornia.launch.preview.team");
        Component progress = ServerLang.translatable("chat.arffornia.launch.stage", 2);
        Flight flight = near
                ? new Flight(team, progress, Optional.empty(), Optional.of(BlockPos.containing(ahead)))
                : new Flight(team, progress, Optional.of(LaunchBearing.step(player.getX(), player.getZ(), ahead.x, ahead.z)), Optional.empty());
        PacketDistributor.sendToPlayer(player, new ClientboundLiveLaunchPacket(look, List.of(flight), 0));
        source.sendSuccess(() -> ServerLang.translatable("commands.arffornia.launch.preview", look.getSerializedName()), false);
        return 1;
    }
}
