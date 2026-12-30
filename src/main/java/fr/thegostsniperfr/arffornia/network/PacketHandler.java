package fr.thegostsniperfr.arffornia.network;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class PacketHandler {
    // 1.1: update_target_name carries a Component (translatable fallbacks) instead of a raw String.
    // 1.2: progression_state syncs the player's active progression.
    // 1.3: multiblocks syncs the structure templates for the Wrench hologram.
    // 1.4: crate definitions, opening sequence and preview (spec 020).
    // 1.5: in-game progression page: session token and targeting by milestone key (spec 018 D2 a);
    //      set_target_milestone (by id) removed with the native graph screen.
    // 1.7: tutorial tracker, client actions, cards, menu and the player's requests and reports (spec 023).
    // 1.8: join a friend (team request, answer, one teleport).
    // 1.9: accelerator pylon screen (spec 022).
    // 1.11: machine menu opens with a fuel slot and a tank (spec 028 Assembler); no new packet.
    // 1.12: tutorial menu and step name the member who leads the plot.
    // 1.13: problem reports: open the screen, the report, its screenshot in parts, the answer.
    // 1.14: the rocket: notices of the launch site, cards of the team's news, and what the quay and the pad say in the Space Elevator's tag.
    // 1.15: a launch seen from afar.
    // 1.16: what happened while the player was away.
    // 1.17: the hat and the pet to draw on a player.
    private static final String PROTOCOL_VERSION = "1.17";

    @SubscribeEvent
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(Arffornia.MODID)
                .versioned(PROTOCOL_VERSION);

        registrar.playToClient(
                ClientboundCapsuleLaunchPacket.TYPE,
                ClientboundCapsuleLaunchPacket.STREAM_CODEC,
                ClientboundCapsuleLaunchPacket::handle
        );

        registrar.playToClient(
                ClientboundUpdateTargetNamePacket.TYPE,
                ClientboundUpdateTargetNamePacket.STREAM_CODEC,
                ClientboundUpdateTargetNamePacket::handle
        );

        registrar.playToClient(
                ClientboundProgressionStatePacket.TYPE,
                ClientboundProgressionStatePacket.STREAM_CODEC,
                ClientboundProgressionStatePacket::handle
        );

        registrar.playToClient(
                ClientboundSiteNoticePacket.TYPE,
                ClientboundSiteNoticePacket.STREAM_CODEC,
                ClientboundSiteNoticePacket::handle
        );

        registrar.playToClient(ClientboundFarLaunchPacket.TYPE, ClientboundFarLaunchPacket.STREAM_CODEC, ClientboundFarLaunchPacket::handle);
        registrar.playToClient(ClientboundCargoShotPacket.TYPE, ClientboundCargoShotPacket.STREAM_CODEC, ClientboundCargoShotPacket::handle);
        registrar.playToClient(ClientboundStageOpenedPacket.TYPE, ClientboundStageOpenedPacket.STREAM_CODEC, ClientboundStageOpenedPacket::handle);
        registrar.playToClient(ClientboundTeamNewsPacket.TYPE, ClientboundTeamNewsPacket.STREAM_CODEC, ClientboundTeamNewsPacket::handle);
        registrar.playToClient(ClientboundOutfitPacket.TYPE, ClientboundOutfitPacket.STREAM_CODEC, ClientboundOutfitPacket::handle);
        registrar.playToClient(ClientboundRecapPacket.TYPE, ClientboundRecapPacket.STREAM_CODEC, ClientboundRecapPacket::handle);

        registrar.playToClient(
                ClientboundElevatorGoalPacket.TYPE,
                ClientboundElevatorGoalPacket.STREAM_CODEC,
                ClientboundElevatorGoalPacket::handle
        );

        registrar.playToClient(
                ClientboundElevatorModulePacket.TYPE,
                ClientboundElevatorModulePacket.STREAM_CODEC,
                ClientboundElevatorModulePacket::handle
        );

        registrar.playToClient(
                ClientboundMultiblocksPacket.TYPE,
                ClientboundMultiblocksPacket.STREAM_CODEC,
                ClientboundMultiblocksPacket::handle
        );

        registrar.playToClient(
                ClientboundCrateDefinitionsPacket.TYPE,
                ClientboundCrateDefinitionsPacket.STREAM_CODEC,
                ClientboundCrateDefinitionsPacket::handle
        );

        registrar.playToClient(
                ClientboundCrateSequencePacket.TYPE,
                ClientboundCrateSequencePacket.STREAM_CODEC,
                ClientboundCrateSequencePacket::handle
        );

        registrar.playToClient(
                ClientboundCratePreviewPacket.TYPE,
                ClientboundCratePreviewPacket.STREAM_CODEC,
                ClientboundCratePreviewPacket::handle
        );

        registrar.playToServer(
                ServerboundEmbedSessionPacket.TYPE,
                ServerboundEmbedSessionPacket.STREAM_CODEC,
                ServerboundEmbedSessionPacket::handle
        );

        registrar.playToClient(
                ClientboundEmbedSessionPacket.TYPE,
                ClientboundEmbedSessionPacket.STREAM_CODEC,
                ClientboundEmbedSessionPacket::handle
        );

        registrar.playToServer(
                ServerboundTargetMilestoneKeyPacket.TYPE,
                ServerboundTargetMilestoneKeyPacket.STREAM_CODEC,
                ServerboundTargetMilestoneKeyPacket::handle
        );

        registrar.playToClient(
                ClientboundTargetMilestoneResultPacket.TYPE,
                ClientboundTargetMilestoneResultPacket.STREAM_CODEC,
                ClientboundTargetMilestoneResultPacket::handle
        );

        registrar.playToServer(
                ServerboundBuildElevatorPacket.TYPE,
                ServerboundBuildElevatorPacket.STREAM_CODEC,
                ServerboundBuildElevatorPacket::handle
        );

        registrar.playToServer(
                ServerboundDeliverModulePacket.TYPE,
                ServerboundDeliverModulePacket.STREAM_CODEC,
                ServerboundDeliverModulePacket::handle
        );

        registrar.playToServer(
                ServerboundLaunchElevatorPacket.TYPE,
                ServerboundLaunchElevatorPacket.STREAM_CODEC,
                ServerboundLaunchElevatorPacket::handle
        );

        registrar.playToServer(ServerboundTeamColourPacket.TYPE, ServerboundTeamColourPacket.STREAM_CODEC, ServerboundTeamColourPacket::handle);

        registrar.playToClient(ClientboundAchievementToastPacket.TYPE, ClientboundAchievementToastPacket.STREAM_CODEC, ClientboundAchievementToastPacket::handle);
        registrar.playToClient(ClientboundAchievementFireworkPacket.TYPE, ClientboundAchievementFireworkPacket.STREAM_CODEC, ClientboundAchievementFireworkPacket::handle);
        registrar.playToClient(ClientboundAchievementsScreenPacket.TYPE, ClientboundAchievementsScreenPacket.STREAM_CODEC, ClientboundAchievementsScreenPacket::handle);
        registrar.playToClient(ClientboundTourGoalsPacket.TYPE, ClientboundTourGoalsPacket.STREAM_CODEC, ClientboundTourGoalsPacket::handle);
        registrar.playToClient(ClientboundTutorialStepPacket.TYPE, ClientboundTutorialStepPacket.STREAM_CODEC, ClientboundTutorialStepPacket::handle);
        registrar.playToClient(ClientboundTutorialActionPacket.TYPE, ClientboundTutorialActionPacket.STREAM_CODEC, ClientboundTutorialActionPacket::handle);
        registrar.playToClient(ClientboundTutorialCardPacket.TYPE, ClientboundTutorialCardPacket.STREAM_CODEC, ClientboundTutorialCardPacket::handle);
        registrar.playToClient(ClientboundTutorialMenuPacket.TYPE, ClientboundTutorialMenuPacket.STREAM_CODEC, ClientboundTutorialMenuPacket::handle);
        registrar.playToClient(ClientboundNextStepsPacket.TYPE, ClientboundNextStepsPacket.STREAM_CODEC, ClientboundNextStepsPacket::handle);
        registrar.playToClient(ClientboundAfterTourPacket.TYPE, ClientboundAfterTourPacket.STREAM_CODEC, ClientboundAfterTourPacket::handle);
        registrar.playToClient(ClientboundPathsPacket.TYPE, ClientboundPathsPacket.STREAM_CODEC, ClientboundPathsPacket::handle);
        registrar.playToServer(ServerboundTutorialRequestPacket.TYPE, ServerboundTutorialRequestPacket.STREAM_CODEC, ServerboundTutorialRequestPacket::handle);
        registrar.playToServer(ServerboundTutorialReportPacket.TYPE, ServerboundTutorialReportPacket.STREAM_CODEC, ServerboundTutorialReportPacket::handle);
        registrar.playToClient(ClientboundPylonScreenPacket.TYPE, ClientboundPylonScreenPacket.STREAM_CODEC, ClientboundPylonScreenPacket::handle);
        registrar.playToServer(ServerboundConfigurePylonPacket.TYPE, ServerboundConfigurePylonPacket.STREAM_CODEC, ServerboundConfigurePylonPacket::handle);
        registrar.playToServer(ServerboundOpenAchievementsPacket.TYPE, ServerboundOpenAchievementsPacket.STREAM_CODEC, ServerboundOpenAchievementsPacket::handle);
        registrar.playToClient(ClientboundOpenProblemReportPacket.TYPE, ClientboundOpenProblemReportPacket.STREAM_CODEC, ClientboundOpenProblemReportPacket::handle);
        registrar.playToClient(ClientboundProblemReportResultPacket.TYPE, ClientboundProblemReportResultPacket.STREAM_CODEC, ClientboundProblemReportResultPacket::handle);
        registrar.playToServer(ServerboundProblemReportPacket.TYPE, ServerboundProblemReportPacket.STREAM_CODEC, ServerboundProblemReportPacket::handle);
        registrar.playToServer(ServerboundProblemScreenshotPacket.TYPE, ServerboundProblemScreenshotPacket.STREAM_CODEC, ServerboundProblemScreenshotPacket::handle);
    }
}