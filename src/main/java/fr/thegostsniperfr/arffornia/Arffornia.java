package fr.thegostsniperfr.arffornia;

import fr.thegostsniperfr.arffornia.command.cosmetic.CosmeticCommand;
import fr.thegostsniperfr.arffornia.cosmetic.Cosmetics;
import fr.thegostsniperfr.arffornia.particle.ModParticles;
import fr.thegostsniperfr.arffornia.sound.ModSounds;
import net.minecraft.ChatFormatting;
import com.mojang.logging.LogUtils;
import fr.thegostsniperfr.arffornia.api.backend.ProgressionBackends;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.api.service.ArfforniaApiService;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.command.ArfforniaCommand;
import fr.thegostsniperfr.arffornia.command.admin.AccountResetCommand;
import fr.thegostsniperfr.arffornia.command.admin.GameModeShortcuts;
import fr.thegostsniperfr.arffornia.compat.CatnipServicesInit;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.ClaimWatch;
import fr.thegostsniperfr.arffornia.compat.arsnouveau.SpellClaims;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.WrenchClaims;
import fr.thegostsniperfr.arffornia.compat.ftbteams.FTBTeamsEventHandler;
import fr.thegostsniperfr.arffornia.config.ServerSecretsConfig;
import fr.thegostsniperfr.arffornia.graph.RecipeGraphDump;
import fr.thegostsniperfr.arffornia.creative.ModCreativeTabs;
import fr.thegostsniperfr.arffornia.item.ModDataComponents;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.item.ModItems;
import fr.thegostsniperfr.arffornia.paths.PathMeeting;
import fr.thegostsniperfr.arffornia.paths.Quests;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.progression.JoinSync;
import fr.thegostsniperfr.arffornia.progression.PlayerRefreshRetries;
import fr.thegostsniperfr.arffornia.progression.Progressions;
import fr.thegostsniperfr.arffornia.recipe.ModRecipes;
import fr.thegostsniperfr.arffornia.recipe.pack.RecipePack;
import fr.thegostsniperfr.arffornia.recipe.pack.RecipePackUpdater;
import fr.thegostsniperfr.arffornia.screen.ModMenuTypes;
import fr.thegostsniperfr.arffornia.shop.RewardHandler;
import fr.thegostsniperfr.arffornia.shop.HttpRewardsClient;
import fr.thegostsniperfr.arffornia.util.Permissions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import fr.thegostsniperfr.arffornia.achievement.Achievements;
import fr.thegostsniperfr.arffornia.trigger.TriggerBus;
import fr.thegostsniperfr.arffornia.tutorial.Tutorials;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import fr.thegostsniperfr.arffornia.compat.create.CreateCompat;
import fr.thegostsniperfr.arffornia.compat.mekanism.MekanismCompat;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import fr.thegostsniperfr.arffornia.command.zone.ZoneCommand;
import fr.thegostsniperfr.arffornia.station.TetherCommand;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

@Mod(Arffornia.MODID)
public class Arffornia {
    public static final String MODID = "arffornia";

    /** The command players type to claim shop rewards; shown as a literal argument in chat hints. */
    public static final Component CLAIM_REWARD_COMMAND = Component.literal("/arffornia shop claim_reward");
    public static final Logger LOGGER = LogUtils.getLogger();

    private RewardHandler rewardHandler;

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public Arffornia(IEventBus modEventBus, ModContainer modContainer) {
        // Register ourselves for server and other game events we are interested in.
        // Note that this is necessary if and only if we want *this* class (Arffornia) to respond directly to events.
        // Do not add this line if there are no @SubscribeEvent-annotated functions in this class, like onServerStarting() below.

        if (ModList.get().isLoaded("ponder")) {
            CatnipServicesInit.initialise();
        }

        ModItems.register(modEventBus);
        ModDataComponents.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModFluids.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        if (ModList.get().isLoaded(CreateCompat.MOD_ID)) {
            CreateCompat.register(modEventBus);
        }
        if (ModList.get().isLoaded(MekanismCompat.MOD_ID)) {
            MekanismCompat.register(modEventBus);
        }
        ModMenuTypes.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModParticles.register(modEventBus);
        ModSounds.register(modEventBus);
        modEventBus.register(RecipePack.class);

        modEventBus.addListener(this::commonSetup);

        // Register event handlers to the FORGE event bus
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(Permissions.class);
        NeoForge.EVENT_BUS.register(RecipePackUpdater.class);
        TriggerBus.subscribe(Achievements.LISTENER);
        TriggerBus.subscribe(Tutorials.LISTENER);
        TriggerBus.subscribe(Quests.LISTENER);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC, "arffornia-common.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC, "arffornia-client.toml");
        // Secrets are only registered (and the file only created) on a dedicated server.
        if (ServerSecretsConfig.shouldRegister(FMLEnvironment.dist)) {
            modContainer.registerConfig(ModConfig.Type.COMMON, ServerSecretsConfig.SPEC, ServerSecretsConfig.FILE_NAME);
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        if (ModList.get().isLoaded("ftbteams")) {
            LOGGER.info("FTB Teams found. Registering compatibility event handler.");
            new FTBTeamsEventHandler();
        }
        if (ModList.get().isLoaded("ftbchunks")) {
            new ClaimWatch();
            WrenchClaims.register();
            MachineClaims.register();
            if (ModList.get().isLoaded("ars_nouveau")) {
                SpellClaims.register();
            }
        }
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        RecipePackUpdater.rememberLoadedPack();
        if (!Files.isRegularFile(RecipePack.file())) {
            LOGGER.error("No recipe datapack at {}: the website recipe locks and bans are not applied until one is downloaded (locks shipped in the mod still apply).", RecipePack.file());
        }
        if (ProgressionBackends.isFake()) {
            // Offline/test mode: no website, so no shop rewards and no /arffornia commands.
            LOGGER.warn("In-memory progression backend active: shop rewards and /arffornia commands are disabled.");
            return;
        }
        this.rewardHandler = new RewardHandler(new HttpRewardsClient(ArfforniaApiService.getInstance().http(), LOGGER), event.getServer());
        Quests.onKitWaiting(this.rewardHandler::announceWaiting);
        PathMeeting.askKitWith(this.rewardHandler::isKitWaiting);
        ArfforniaCommand.register(event.getServer().getCommands().getDispatcher(), this.rewardHandler);
    }

    /** A data reload rebuilds the command tree; the first registration happens in {@link #onServerStarting}. */
    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        // Zones and the account reset go through no HTTP client of their own, so they exist with the in-memory backend too
        // (the zone preview and the GameTests run on it).
        event.getDispatcher().register(Commands.literal("arffornia").then(ZoneCommand.register()).then(TetherCommand.register())
                .then(AccountResetCommand.register())
                .then(CosmeticCommand.register())
                .then(fr.thegostsniperfr.arffornia.rocket.RocketCommand.register()));
        GameModeShortcuts.register(event.getDispatcher());
        if (this.rewardHandler != null) {
            ArfforniaCommand.register(event.getDispatcher(), this.rewardHandler);
        }
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        String dumpDir = System.getProperty(RecipeGraphDump.STARTUP_PROPERTY);
        if (dumpDir != null) {
            // Headless extraction for the graph tool: dump everything, then stop without touching the API.
            try {
                RecipeGraphDump.write(event.getServer(), Path.of(dumpDir));
            } catch (IOException e) {
                LOGGER.error("Recipe graph dump failed", e);
            }
            event.getServer().halt(false);
            return;
        }

        Progressions.refreshAll(event.getServer());
    }

    /**
     * Fired when a player joins the server.
     * 1. Ensure the player exists in the backend database.
     * 2. Once confirmed, resync their FTB team, record the daily streak and check for rewards.
     */
    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Progressions.sendCachedState(player);
        }
        if (this.rewardHandler != null && event.getEntity() instanceof ServerPlayer player) {
            JoinSync.start(player,
                    () -> ArfforniaApiService.getInstance().ensurePlayerExists(player.getUUID(), player.getName().getString()),
                    () -> syncRegisteredPlayer(player),
                    () -> {
                        player.sendSystemMessage(Component.translatable("chat.arffornia.sync_failed").withStyle(ChatFormatting.RED));
                        LOGGER.error("Failed to ensure player {} exists in the database.", player.getName().getString());
                    });
        }
    }

    private void syncRegisteredPlayer(ServerPlayer player) {
        this.rewardHandler.onPlayerJoined(player);
        Quests.onJoin(player);
        Cosmetics.refresh(player);
        CompletableFuture<Boolean> teamSynced = ModList.get().isLoaded("ftbteams")
                ? FTBTeamsEventHandler.syncCurrentTeam(player.server, player.getUUID())
                : CompletableFuture.completedFuture(true);
        PlayerRefreshRetries.afterTeamSync(player, teamSynced);
    }
}
