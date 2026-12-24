package fr.thegostsniperfr.arffornia.progression;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import fr.thegostsniperfr.arffornia.i18n.LanguageWatch;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialSandbox;
import fr.thegostsniperfr.arffornia.tutorial.TutorialUi;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;
import java.util.UUID;

/** Keeps the HUD's goal line on the team's target: sent on join, on every change of the progression or the model, and when the player picks another language. */
@EventBusSubscriber(modid = Arffornia.MODID)
public final class TargetNameSync {
    private static final int TICKS_BETWEEN_CHECKS = 20;
    private static final LanguageWatch<UUID> LANGUAGES = new LanguageWatch<>();
    private static int ticks;

    private TargetNameSync() {
    }

    /** Call on the server thread. */
    public static void send(ServerPlayer player) {
        LANGUAGES.remember(player.getUUID(), player.clientInformation().language());
        PacketDistributor.sendToPlayer(player, goalOf(player).withSite(PlacedElevators.get(player.server).has(Progressions.activeProgressionOf(player))));
        PacketDistributor.sendToPlayer(player, TutorialSandbox.goalsOf(player));
    }

    /** To every online player whose team {@code progressionId} is. Call on the server thread. */
    public static void sendToTeam(MinecraftServer server, long progressionId) {
        server.getPlayerList().getPlayers().stream().filter(player -> Progressions.activeProgressionOf(player) == progressionId).forEach(TargetNameSync::send);
    }

    /** What the HUD line says for {@code player}: their team's open target, else that a goal is to be chosen. */
    private static ClientboundUpdateTargetNamePacket goalOf(ServerPlayer player) {
        String language = player.clientInformation().language();
        Optional<ClientboundUpdateTargetNamePacket> tour = TutorialSandbox.goalOf(player, language);
        if (tour.isPresent()) {
            return tour.get();
        }
        Optional<Component> lesson = TutorialUi.dueLesson(player);
        if (lesson.isPresent()) {
            return ClientboundUpdateTargetNamePacket.lesson(lesson.get());
        }
        Optional<ProgressionSnapshot> progression = Progressions.find(player.server, Progressions.activeProgressionOf(player));
        if (progression.isEmpty()) {
            return ClientboundUpdateTargetNamePacket.milestone(Component.translatable("hud.arffornia.target.error"));
        }
        if (!progression.get().hasOpenTarget()) {
            StageModule module = progression.get().module();
            return module != null && module.isLastStep() ? ClientboundUpdateTargetNamePacket.module() : ClientboundUpdateTargetNamePacket.choose();
        }
        return ClientboundUpdateTargetNamePacket.milestone(Optional.ofNullable(progression.get().targetKey())
                .flatMap(key -> ProgressionModels.current(player.server).titleIn(key, language))
                .<Component>map(WebsiteText::of).orElseGet(() -> Component.translatable("hud.arffornia.target.unknown")));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (++ticks < TICKS_BETWEEN_CHECKS) {
            return;
        }
        ticks = 0;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (LANGUAGES.changed(player.getUUID(), player.clientInformation().language())) {
                send(player);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LANGUAGES.forget(event.getEntity().getUUID());
    }
}
