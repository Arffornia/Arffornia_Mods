package fr.thegostsniperfr.arffornia.client.tutorial;

import com.mojang.blaze3d.platform.NativeImage;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.api.WebsiteText;
import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.client.Keybindings;
import fr.thegostsniperfr.arffornia.client.help.HelpScreen;
import fr.thegostsniperfr.arffornia.client.keys.BeginnerKeysScreen;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import fr.thegostsniperfr.arffornia.client.screen.title.ArfTitleScreen;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Screenshot harness for spec 023 work item 5, inert unless {@code -Darffornia.tutorial.screens=<dir>} is set (the
 * {@code clientTutorials} run, {@code make tutorial-screens}): creates a flat world, lets the server send the real
 * welcome card, then shows each screen and HUD state with demo data, screenshots it in the language of
 * {@code options.txt} and halts (see {@code ScreenTestRun} for why halt).
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class TutorialScreenTestRun {
    static final String PROPERTY = "arffornia.tutorial.screens";
    private static final List<String> SHOTS = List.of("welcome", "tracker", "tracker-compact", "tracker-recipe", "highlight", "trail", "trail-night", "chip", "queue", "tip",
            "notice", "menu-tutorials", "menu-playing", "menu-member", "restart-confirm", "menu-rules", "menu-tips", "menu-settings", "card-room", "card-resume", "card-confirm", "friend-list", "card-friend", "card-teleport", "camera",
            "pause", "help", "help-search", "help-nothing", "paths", "path-selected", "path-chosen", "keys", "keys-missing", "guide", "guide-tutorials", "guide-rules",
            "guide-machines", "guide-parts");
    private static final long SETTLE_MS = 1800;
    /** A 16-character name, the longest a player can have, for the greyed-out buttons' tooltip. */
    public static final String DEMO_LEADER = "Alexandrina_4242";
    /** Off to the right and far enough that the trail shows (it hides near the target or while the player looks at it). */
    private static final int[] TRAIL_TARGET = {6, 0, -14};
    private static final long WORLD_MS = 6000;

    private enum Phase { TITLE, LOADING, SHOOTING }

    private static Phase phase = Phase.TITLE;
    private static int shot = -1;
    private static long at;
    private static boolean armed;

    private TutorialScreenTestRun() {
    }

    private static boolean french() {
        return Minecraft.getInstance().options.languageCode.startsWith("fr");
    }

    private static Component say(String en, String fr) {
        return WebsiteText.of(french() ? fr : en);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        String dir = System.getProperty(PROPERTY);
        if (dir == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            switch (phase) {
                case TITLE -> {
                    if (mc.getOverlay() == null && (mc.screen instanceof TitleScreen || mc.screen instanceof ArfTitleScreen)) {
                        LevelSettings settings = new LevelSettings("arffornia-tutorial-screens", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                                new GameRules(), WorldDataConfiguration.DEFAULT);
                        mc.createWorldOpenFlows().createFreshLevel("arffornia-tutorial-screens", settings, new WorldOptions(0L, false, false),
                                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                                mc.screen);
                        phase = Phase.LOADING;
                    }
                }
                case LOADING -> {
                    if (mc.player != null && mc.getSingleplayerServer() != null && mc.screen instanceof WelcomeScreen) {
                        if (at == 0) {
                            at = Util.getMillis();
                            build(mc.getSingleplayerServer());
                        }
                        if (Util.getMillis() - at > WORLD_MS) {
                            phase = Phase.SHOOTING;
                            shot = 0;
                            at = Util.getMillis();
                        }
                    }
                }
                case SHOOTING -> {
                    if (!armed && Util.getMillis() - at > SETTLE_MS) {
                        armed = true;
                    }
                }
            }
        } catch (Exception e) {
            Arffornia.LOGGER.error("Tutorial screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    /** A Space Elevator and a crafting table in front of the player, for the highlight. */
    private static void build(IntegratedServer server) {
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            BlockPos base = player.blockPosition();
            player.teleportTo(server.overworld(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 180, 15);
            server.overworld().setBlockAndUpdate(base.offset(-2, 0, -6), ModBlocks.SPACE_ELEVATOR.get().defaultBlockState());
            server.overworld().setBlockAndUpdate(base.offset(0, 0, -6), Blocks.CRAFTING_TABLE.defaultBlockState());
            server.overworld().setBlockAndUpdate(base.offset(TRAIL_TARGET[0], TRAIL_TARGET[1], TRAIL_TARGET[2]),
                    ModBlocks.SMELTER_CONTROLLER.get().defaultBlockState());
            server.overworld().setDayTime(6000);
        });
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        String dir = System.getProperty(PROPERTY);
        if (dir == null || !armed) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            Path out = Path.of(dir);
            Files.createDirectories(out);
            String lang = mc.options.languageCode;
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(out.resolve("tutorial-" + String.format("%02d", shot) + "-" + SHOTS.get(shot) + "-" + lang + ".png"));
            }
            armed = false;
            shot++;
            at = Util.getMillis();
            if (shot >= SHOTS.size()) {
                Files.writeString(out.resolve("done-" + lang + ".txt"), "ok\n");
                Runtime.getRuntime().halt(0);
            }
            Arffornia.LOGGER.info("Tutorial screen test: preparing {}", SHOTS.get(shot));
            prepare(mc, SHOTS.get(shot));
        } catch (Exception e) {
            Arffornia.LOGGER.error("Tutorial screen test failed", e);
            Runtime.getRuntime().halt(1);
        }
    }

    public static ClientboundTutorialStepPacket demoStep() {
        return new ClientboundTutorialStepPacket("arffornia:new_player", say("The tour", "La visite"), 4, 7,
                say("Deliver: put the items in the Space Elevator", "Livre : mets les objets dans l'ascenseur spatial"),
                Optional.of(say("Take them from the crate, then press Launch. Delivering is the only way to finish a goal.",
                        "Prends-les dans la caisse, puis appuie sur Lancer. Livrer est le seul moyen de finir un objectif.")),
                new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), "milestone_delivered", true, "");
    }

    public static ClientboundTutorialMenuPacket demoMenu(String tab) {
        List<ClientboundTutorialMenuPacket.Row> rows = List.of(
                new ClientboundTutorialMenuPacket.Row("arffornia:new_player", say("The tour", "La visite"), new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), 4,
                        "paused", 4, 7, false, false, true),
                new ClientboundTutorialMenuPacket.Row("arffornia:first_steps", say("First steps", "Premiers pas"), new ItemStack(Items.CRAFTING_TABLE), 15,
                        "completed", 4, 4, true, true, false),
                new ClientboundTutorialMenuPacket.Row("arffornia:noyau_module", say("The Noyau module", "Le module Noyau"), new ItemStack(Items.BEACON), 6,
                        "not_started", 0, 5, false, true, false));
        List<ClientboundTutorialMenuPacket.Tip> tips = List.of(
                new ClientboundTutorialMenuPacket.Tip(new ItemStack(Items.CRAFTING_TABLE),
                        say("Locked. Unlocked by the goal First power.", "Bloquée. Débloquée par l'objectif Première énergie."),
                        say("Press %key:key.arffornia.open_graph% to see it.", "Appuie sur %key:key.arffornia.open_graph% pour le voir."), "factory"),
                new ClientboundTutorialMenuPacket.Tip(new ItemStack(Items.WHITE_BANNER),
                        say("Your team shares one progression and its unlocks.", "Ton équipe partage une progression et ses déblocages."), Component.empty(), "team"),
                new ClientboundTutorialMenuPacket.Tip(new ItemStack(Items.REDSTONE),
                        say("This machine needs power.", "Cette machine a besoin d'énergie."), Component.empty(), "factory"));
        List<ClientboundTutorialMenuPacket.Category> categories = List.of(new ClientboundTutorialMenuPacket.Category("factory", true),
                new ClientboundTutorialMenuPacket.Category("team", true), new ClientboundTutorialMenuPacket.Category("builder", false),
                new ClientboundTutorialMenuPacket.Category("basics", true));
        return new ClientboundTutorialMenuPacket(rows, tips, categories, "", false, tab, "");
    }

    /** The menu while the tour runs in its plot: Leave and Skip step, then Restart, Previous step and Watch the preview. */
    public static ClientboundTutorialMenuPacket demoMenuPlaying() {
        return demoMenuPlaying("");
    }

    /** {@link #demoMenuPlaying()} for a member while {@code leader} leads the plot: Restart and Previous step are greyed out. */
    public static ClientboundTutorialMenuPacket demoMenuPlaying(String leader) {
        ClientboundTutorialMenuPacket base = demoMenu("tutorials");
        List<ClientboundTutorialMenuPacket.Row> rows = new java.util.ArrayList<>(base.tutorials());
        ClientboundTutorialMenuPacket.Row tour = rows.getFirst();
        rows.set(0, new ClientboundTutorialMenuPacket.Row(tour.id(), tour.title(), tour.icon(), tour.minutes(), "in_progress", 4, 9, false, false, true));
        return new ClientboundTutorialMenuPacket(rows, base.tips(), base.categories(), tour.id(), true, "tutorials", leader);
    }

    private static void searched(Minecraft mc, String question) {
        HelpScreen help = new HelpScreen();
        mc.setScreen(help);
        help.ask(question);
    }

    private static void prepare(Minecraft mc, String name) {
        TutorialClient client = TutorialClient.INSTANCE;
        mc.getToasts().clear();
        ClientConfig.TUTORIAL_COMPACT.set(false);
        if (!name.startsWith("menu-") || !(mc.screen instanceof TutorialMenuScreen)) {
            mc.setScreen(null);
        }
        switch (name) {
            case "help" -> mc.setScreen(new HelpScreen());
            case "help-search" -> searched(mc, french() ? "avoir de l'electricité" : "how do I get power");
            case "help-nothing" -> searched(mc, "xyzzy");
            case "paths", "path-selected" -> TutorialClient.request(Request.PATHS, "");
            case "path-chosen" -> TutorialClient.request(Request.PATH_CHOICE, "workshop");
            case "keys" -> mc.setScreen(new BeginnerKeysScreen());
            case "keys-missing" -> {
                Keybindings.OPEN_GRAPH_KEY.setKey(InputConstants.UNKNOWN);
                mc.setScreen(new BeginnerKeysScreen());
            }
            case "tracker" -> client.showForTests(demoStep(), 0, 0, 0);
            case "tracker-compact" -> {
                client.showForTests(demoStep(), 0, 0, 0);
                ClientConfig.TUTORIAL_COMPACT.set(true);
            }
            case "tracker-recipe" -> {
                // The pack's Space Elevator recipe needs Sophisticated Storage, absent here: a vanilla recipe shows the same row.
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var inventory = server.getPlayerList().getPlayers().getFirst().getInventory();
                    inventory.clearContent();
                    inventory.add(new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 3));
                    inventory.add(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 2));
                    inventory.add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 1));
                });
                client.showForTests(new ClientboundTutorialStepPacket("arffornia:first_steps", say("First steps", "Premiers pas"), 1, 4,
                        say("Craft a Space Elevator", "Fabrique un ascenseur spatial"),
                        Optional.of(say("The tracker lists what is missing.", "Le suivi liste ce qui manque.")),
                        new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), "item_crafted", true, ""), 0, 0, 0);
                client.action(new ClientboundTutorialActionPacket("hud", "{\"progress\":\"recipe:minecraft:piston\"}", Optional.empty()));
            }
            case "highlight" -> {
                client.showForTests(new ClientboundTutorialStepPacket("arffornia:new_player", say("The tour", "La visite"), 2, 7,
                        say("Place the Space Elevator on the pad", "Pose l'ascenseur spatial sur le socle"),
                        Optional.of(say("The pad glows. Its lights turn on.", "Le socle brille. Ses lumières s'allument.")),
                        new ItemStack(ModBlocks.SPACE_ELEVATOR.get()), "place_block", true, ""), 0, 0, 0);
                BlockPos base = mc.player.blockPosition();
                client.action(new ClientboundTutorialActionPacket("highlight", "{\"target\":{\"block\":[-2,0,-6]}}", Optional.of(base)));
                client.action(new ClientboundTutorialActionPacket("hud", "{\"progress\":\"1 / 1\"}", Optional.of(base)));
            }
            case "trail", "trail-night" -> {
                long time = name.equals("trail") ? 6000 : 18000;
                mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().overworld().setDayTime(time));
                client.showForTests(new ClientboundTutorialStepPacket("arffornia:new_player", say("The tour", "La visite"), 7, 9,
                        say("Press %key:key.use% on the %item:arffornia:smelter_controller% with the %item:arffornia:wrench%",
                                "Fais %key:key.use% sur le %item:arffornia:smelter_controller% avec la %item:arffornia:wrench%"),
                        Optional.of(say("The Wrench joins the blocks into one working machine.", "La clé à molette assemble les blocs en une seule machine.")),
                        new ItemStack(ModBlocks.SMELTER_CONTROLLER.get()), "multiblock_formed", true, ""), 0, 0, 0);
                BlockPos base = mc.player.blockPosition();
                client.action(new ClientboundTutorialActionPacket("highlight", "{\"target\":{\"block\":[" + TRAIL_TARGET[0] + "," + TRAIL_TARGET[1] + ","
                        + TRAIL_TARGET[2] + "]}}", Optional.of(base)));
            }
            case "chip" -> {
                mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().overworld().setDayTime(6000));
                client.showForTests(null, 600_000, 0, 0);
            }
            case "queue" -> client.showForTests(null, 0, 2, 3);
            case "tip" -> {
                client.showForTests(null, 0, 0, 0);
                client.action(new ClientboundTutorialActionPacket("toast",
                        "{\"text\":{\"en\":\"Locked. Unlocked by the goal First power. %key:key.arffornia.open_graph% to see it.\",\"fr\":\"Bloquée. Débloquée par l'objectif Première énergie. %key:key.arffornia.open_graph% pour le voir.\"},\"icon\":\"minecraft:crafting_table\"}",
                        Optional.empty()));
            }
            case "notice" -> client.card(new ClientboundTutorialCardPacket(ClientboundTutorialCardPacket.Card.NOTICE, "",
                    Component.translatable("gui.arffornia.tutorial.notice.unknown"), 0, 0));
            case "menu-tutorials" -> mc.setScreen(new TutorialMenuScreen(demoMenu("tutorials"), "tutorials"));
            case "menu-playing" -> mc.setScreen(new TutorialMenuScreen(demoMenuPlaying(), "tutorials"));
            case "menu-member" -> mc.setScreen(new TutorialMenuScreen(demoMenuPlaying(DEMO_LEADER), "tutorials"));
            case "restart-confirm" -> RestartConfirm.open(null, say("The tour", "La visite"), true);
            case "menu-rules", "menu-tips", "menu-settings" -> {
                mc.setScreen(new TutorialMenuScreen(demoMenu("tutorials"), "tutorials"));
                if (mc.screen instanceof TutorialMenuScreen menu) {
                    menu.showTab(name.substring("menu-".length()));
                }
            }
            case "card-room" -> mc.setScreen(new TutorialCardScreen(TutorialCardScreen.Kind.ROOM_READY, "arffornia:new_player",
                    say("The tour", "La visite"), 0, 30));
            case "card-resume" -> mc.setScreen(new TutorialCardScreen(TutorialCardScreen.Kind.RESUME, "arffornia:new_player",
                    say("The tour", "La visite"), 4, 0));
            case "card-confirm" -> mc.setScreen(new TutorialCardScreen(TutorialCardScreen.Kind.CONFIRM, "arffornia:new_player",
                    say("A goal (milestone) is what your team works toward. Ready to pick one?",
                            "Un objectif (jalon), c'est ce que ton équipe vise. Prêt à en choisir un ?"), 0, 0));
            case "friend-list" -> mc.setScreen(new FriendScreen());
            case "card-friend" -> mc.setScreen(new TutorialCardScreen(TutorialCardScreen.Kind.FRIEND_REQUEST, "00000000-0000-0000-0000-000000000001",
                    say("Alex", "Alex"), 0, 120));
            case "card-teleport" -> mc.setScreen(new TutorialCardScreen(TutorialCardScreen.Kind.TELEPORT, "00000000-0000-0000-0000-000000000001",
                    say("Alex", "Alex"), 0, 0));
            case "camera" -> {
                client.showForTests(new ClientboundTutorialStepPacket("arffornia:new_player", say("The tour", "La visite"), 1, 7,
                        say("Welcome to your factory", "Bienvenue dans ton usine"), Optional.empty(), ItemStack.EMPTY, "cinematic_done", true, ""), 0, 0, 0);
                BlockPos base = mc.player.blockPosition();
                client.action(new ClientboundTutorialActionPacket("camera_tour", "{\"shots\":[{\"points\":[[6,6,4],[0,5,-2],[-6,6,4]],\"seconds\":10,"
                        + "\"caption\":\"tutorial.arffornia.new_player.preview.pad\"}]}", Optional.of(base)));
            }
            case "pause" -> {
                TutorialCamera.stop(false);
                client.showForTests(demoStep(), 0, 0, 0);
                mc.setScreen(new PauseScreen(true));
            }
            case "guide" -> {
                client.showForTests(null, 0, 0, 0);
                TutorialGuide.open("getting-started/building.md");
            }
            case "guide-tutorials" -> TutorialGuide.open("getting-started/tutorials.md");
            case "guide-rules" -> TutorialGuide.open("getting-started/rules.md");
            case "guide-machines" -> TutorialGuide.open("multiblocks/index.md");
            case "guide-parts" -> TutorialGuide.open("components/stage-2.md");
            default -> {
            }
        }
    }
}
