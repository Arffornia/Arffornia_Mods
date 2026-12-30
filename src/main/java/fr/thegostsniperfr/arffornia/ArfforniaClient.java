package fr.thegostsniperfr.arffornia;

import fr.thegostsniperfr.arffornia.client.create.KineticPortGear;
import fr.thegostsniperfr.arffornia.compat.create.CreateCompat;
import fr.thegostsniperfr.arffornia.client.particle.KilnSmokeParticle;
import fr.thegostsniperfr.arffornia.particle.ModParticles;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.client.multiblock.AssemblerRenderer;
import fr.thegostsniperfr.arffornia.client.multiblock.BuiltBlocksRenderer;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockMachineRenderer;
import fr.thegostsniperfr.arffornia.client.rocket.QuayRenderer;
import fr.thegostsniperfr.arffornia.client.multiblock.SettlingTankRenderer;
import fr.thegostsniperfr.arffornia.client.multiblock.TunnelKilnRenderer;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.web.ProgressionWebSession;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.progression.web.ProgressionWebHooks;
import fr.thegostsniperfr.arffornia.client.crate.CrateKeyModels;
import fr.thegostsniperfr.arffornia.client.crate.CratePreviewScreen;
import fr.thegostsniperfr.arffornia.client.crate.CrateRenderer;
import fr.thegostsniperfr.arffornia.crate.CrateClientHooks;
import fr.thegostsniperfr.arffornia.client.screen.MachineScreen;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterScreen;
import fr.thegostsniperfr.arffornia.machine.MachineMenu;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import fr.thegostsniperfr.arffornia.client.screen.SettlingTankScreen;
import fr.thegostsniperfr.arffornia.client.screen.SpaceElevatorScreen;
import fr.thegostsniperfr.arffornia.screen.ModMenuTypes;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import fr.thegostsniperfr.arffornia.item.StationCompassItem;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.client.renderer.item.CompassItemPropertyFunction;
import net.minecraft.client.renderer.item.ItemProperties;

@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class ArfforniaClient {
    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event) {
        final ModContainer modContainer = ModLoadingContext.get().getActiveContainer();

        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        CrateClientHooks.set(CratePreviewScreen::open);
        fr.thegostsniperfr.arffornia.achievement.AchievementClientHooks.set(
                fr.thegostsniperfr.arffornia.client.achievement.AchievementToasts::offer,
                fr.thegostsniperfr.arffornia.client.achievement.AchievementFireworks::burst,
                fr.thegostsniperfr.arffornia.client.achievement.AchievementsScreen::open);
        ProgressionWebHooks.set(ProgressionWebSession.INSTANCE);
        fr.thegostsniperfr.arffornia.station.TetherClientHooks.set(fr.thegostsniperfr.arffornia.client.station.TetherCapsules::launch);
        fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks.set(fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient.INSTANCE);
        fr.thegostsniperfr.arffornia.report.ReportClientHooks.set(fr.thegostsniperfr.arffornia.client.report.ProblemReportClient.INSTANCE);
        WebProgression.init();
        fr.thegostsniperfr.arffornia.client.ponder.ArfforniaPonder.register();
        fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient.registerAction("scene",
                (args, origin) -> fr.thegostsniperfr.arffornia.client.ponder.ArfforniaPonder.openScene(args.get("id").getAsString()));

        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.SPACE_ELEVATOR.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.SPACE_ELEVATOR_PART_BLOCK.get(), RenderType.cutout());

            ItemProperties.register(ModItems.STATION_COMPASS.get(), ResourceLocation.withDefaultNamespace("angle"),
                    new CompassItemPropertyFunction((level, stack, entity) -> StationCompassItem.target(stack).orElse(null)));
        });
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.SPACE_ELEVATOR_MENU.get(), SpaceElevatorScreen::new);
        event.<MachineMenu, AbstractContainerScreen<MachineMenu>>register(ModMenuTypes.MACHINE_MENU.get(),
                (menu, inventory, title) -> SmelterScreen.isSmelter(menu) ? new SmelterScreen(menu, inventory, title) : new MachineScreen(menu, inventory, title));
        event.register(ModMenuTypes.SETTLING_TANK_MENU.get(), SettlingTankScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        CrateKeyModels.registerAdditional(event);
        event.register(CrateRenderer.BASE);
        event.register(CrateRenderer.LID);
        event.register(CrateRenderer.SEAMS);
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        CrateKeyModels.wrap(event);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.KILN_SMOKE.get(), KilnSmokeParticle.Provider::kiln);
        event.registerSpriteSet(ModParticles.SMELTER_SMOKE.get(), KilnSmokeParticle.Provider::smelter);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.SMELTER_BE.get(), context -> new MultiblockMachineRenderer(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "smelter")));
        event.registerBlockEntityRenderer(ModBlockEntities.ALLOY_FURNACE_BE.get(), context -> new BuiltBlocksRenderer<>());
        event.registerBlockEntityRenderer(ModBlockEntities.ASSEMBLER_BE.get(), context -> new AssemblerRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.SETTLING_TANK_BE.get(), context -> new SettlingTankRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.TUNNEL_KILN_BE.get(), context -> new TunnelKilnRenderer());
        event.registerBlockEntityRenderer(ModBlockEntities.CRATE_BE.get(), CrateRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPACE_ELEVATOR_BE.get(), QuayRenderer::new);
        if (ModList.get().isLoaded(CreateCompat.MOD_ID)) {
            KineticPortGear.register(event);
        }
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(Keybindings.OPEN_GRAPH_KEY);
        event.register(fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.MENU);
        event.register(fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.HINT);
        event.register(fr.thegostsniperfr.arffornia.client.tutorial.TutorialKeys.HELP);
    }
}