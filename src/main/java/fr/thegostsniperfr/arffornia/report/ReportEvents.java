package fr.thegostsniperfr.arffornia.report;

import com.mojang.brigadier.arguments.StringArgumentType;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.network.ClientboundOpenProblemReportPacket;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** {@code /bug [sentence]} opens the report screen: nothing leaves before the player saw what is sent. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class ReportEvents {
    private ReportEvents() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bug")
                .executes(ctx -> open(ctx.getSource().getPlayerOrException(), ""))
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> open(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "message")))));
    }

    private static int open(ServerPlayer player, String message) {
        PacketDistributor.sendToPlayer(player, new ClientboundOpenProblemReportPacket(
                message.length() > ReportText.MAX_MESSAGE ? message.substring(0, ReportText.MAX_MESSAGE) : message));
        return 1;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ProblemReports.forget(event.getEntity().getUUID());
    }
}
