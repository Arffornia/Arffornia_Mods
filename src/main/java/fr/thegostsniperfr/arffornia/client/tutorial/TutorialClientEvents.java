package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.client.gui.KitContainerScreen;
import fr.thegostsniperfr.arffornia.client.recap.RecapToast;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.client.screen.smelter.SmelterScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.gui.PauseMenuButtons;
import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.client.help.HelpScreen;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;
import fr.thegostsniperfr.arffornia.progression.SyncedProgressionState;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;
import java.util.Map;

/** Wires the tutorial client into the game: keys, ticks, the HUD, the world and screen highlights, the pause menu. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class TutorialClientEvents {
    /** Screens a step can wait on ({@code screen_opened}), by class name: some are not visible from here. */
    private static final Map<String, String> SCREEN_IDS = Map.of(
            "WebProgressionScreen", "viewer",
            "SpaceElevatorScreen", "space_elevator",
            "MachineScreen", "machine",
            "SmelterScreen", "machine",
            "AchievementsScreen", "achievements",
            "InventoryScreen", "inventory",
            "CraftingScreen", "crafting_table",
            "MachineSheetScreen", "machine_sheet");

    private static boolean wasPauseMenuOpen;

    /** Between the pointer and a vanilla tooltip. */
    private static final int TOOLTIP_GAP = 12;
    /** The frame around its text. */
    private static final int TOOLTIP_EDGE = 4;

    /** The game turns by the cube of 0.6 times the sensitivity plus 0.2. */
    private static final double NO_TURN = -0.2 / 0.6;

    private static int hintHeld;
    private static boolean skipSent;

    private TutorialClientEvents() {
    }

    private static boolean tracking() {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return step != null && step.visible();
    }

    private static boolean isLessonDue() {
        return SyncedProgressionState.goal().kind() == ClientboundUpdateTargetNamePacket.Kind.LESSON;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        TutorialClient.INSTANCE.tick(mc);
        TutorialTrail.tick(mc);
        reportPauseMenuClosed(mc);
        if (TutorialCamera.active()) {
            return;
        }
        while (TutorialKeys.MENU.consumeClick()) {
            TutorialMenuScreen.open(isLessonDue() ? "tutorials" : "");
        }
        while (TutorialKeys.HELP.consumeClick()) {
            mc.setScreen(new HelpScreen());
        }
        while (TutorialKeys.HINT.consumeClick()) {
            // The press is read from isDown below: a short press toggles, a long one skips.
        }
        if (TutorialKeys.HINT.isDown() && mc.screen == null) {
            hintHeld++;
            if (hintHeld >= TutorialKeys.HOLD_TO_SKIP_TICKS && !skipSent && (tracking() || isLessonDue() && Followed.current() == null)) {
                skipSent = true;
                TutorialClient.request(tracking() ? Request.SKIP_STEP : Request.LESSON_LATER, "");
            }
        } else {
            if (hintHeld > 0 && hintHeld < TutorialKeys.HOLD_TO_SKIP_TICKS && !TipToast.dismissKnown() && !RecapToast.dismiss() && tracking()) {
                ClientConfig.TUTORIAL_COMPACT.set(!ClientConfig.TUTORIAL_COMPACT.get());
            }
            hintHeld = 0;
            skipSent = false;
        }
    }

    /** Not when it opens: its buttons leave a tip no room, and a player who quits from there would lose it. */
    private static void reportPauseMenuClosed(Minecraft mc) {
        if (wasPauseMenuOpen && mc.screen == null) {
            TutorialClient.report("pause_menu_closed", "");
        }
        wasPauseMenuOpen = mc.screen instanceof PauseScreen pause && pause.showsPauseMenu();
    }

    /** Before the game and the other mods read the keys of this tick. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeys(ClientTickEvent.Pre event) {
        if (TutorialCamera.active()) {
            TutorialCamera.keys(Minecraft.getInstance());
        }
    }

    /** The crosshair is the film's, so a click would reach a block the player is not looking at. */
    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (TutorialCamera.active()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** The mouse does not turn a head the player cannot see. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        if (TutorialCamera.active()) {
            event.setMouseSensitivity(NO_TURN);
        }
    }

    static float holdProgress() {
        return hintHeld <= 2 || skipSent ? 0 : Math.min(1, hintHeld / (float) TutorialKeys.HOLD_TO_SKIP_TICKS);
    }

    /** A tooltip that would cover the tracker opens on the other side of the pointer, or above the tracker when it is too wide for that side. */
    @SubscribeEvent
    public static void onTooltip(RenderTooltipEvent.Pre event) {
        ToastClearance.Area tracker = TutorialHud.trackerArea();
        if (tracker == null || Minecraft.getInstance().screen == null) {
            return;
        }
        int tooltipWidth = event.getComponents().stream().mapToInt(line -> line.getWidth(event.getFont())).max().orElse(0);
        int tooltipHeight = event.getComponents().stream().mapToInt(ClientTooltipComponent::getHeight).sum() + 2;
        ToastClearance.Area tooltip = new ToastClearance.Area(event.getX() + TOOLTIP_GAP - TOOLTIP_EDGE, event.getY() - TOOLTIP_GAP - TOOLTIP_EDGE,
                tooltipWidth + 2 * TOOLTIP_EDGE, tooltipHeight + 2 * TOOLTIP_EDGE);
        if (!tooltip.overlaps(tracker)) {
            return;
        }
        int left = event.getX() - TOOLTIP_GAP - tooltipWidth;
        int above = Mth.floor(tracker.y()) - TOOLTIP_EDGE - tooltipHeight;
        if (left >= TOOLTIP_EDGE) {
            event.setX(left - TOOLTIP_GAP);
        } else if (above >= TOOLTIP_EDGE) {
            event.setY(above + TOOLTIP_GAP);
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        TutorialCamera.frame();
    }

    @SubscribeEvent
    public static void onMovement(MovementInputUpdateEvent event) {
        if (TutorialCamera.active()) {
            var input = event.getInput();
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (TutorialCamera.active()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (CinematicBodies.hidden(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player && CinematicBodies.hidden(player)) {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (TutorialCamera.active()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (TutorialCamera.active()) {
            TutorialCamera.overlay(event.getGuiGraphics());
            return;
        }
        if (!mc.options.hideGui && !RocketClient.followsLaunch() && (mc.screen == null || mc.screen instanceof ChatScreen)) {
            TutorialTrail.renderPointer(event.getGuiGraphics(), mc);
            TutorialHud.render(event.getGuiGraphics(), holdProgress());
        }
        TutorialCamera.returnOverlay(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        TutorialHighlights.renderWorld(event);
        TutorialTrail.render(event);
    }

    /** The game's own toasts are stacked over the tracker, and say nothing a step or the lesson to take needs. */
    @SubscribeEvent
    public static void onToast(ToastAddEvent event) {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        if ((step != null && step.visible() || isLessonDue()) && (event.getToast() instanceof RecipeToast || event.getToast() instanceof AdvancementToast)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof AbstractContainerScreen<?> container
                && (TutorialHighlights.hasScreenHighlight(screen) || TutorialHighlights.screenHint(screen) != null || TutorialHud.showsRecipeIn(screen))) {
            var g = event.getGuiGraphics();
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            TutorialHighlights.renderScreen(screen, g);
            TutorialHud.renderBeside(g, leftOf(container), container.getGuiTop(), container.getGuiLeft() + container.getXSize(),
                    container.getGuiTop() + container.getYSize(), container instanceof KitContainerScreen<?> kit ? kit.freeCorner() : null);
            g.pose().popPose();
        }
    }

    /** Where the panel starts, its open recipe book and the book's tabs included: vanilla draws them 86 px left of the middle. */
    private static int leftOf(AbstractContainerScreen<?> screen) {
        boolean bookOpen = screen instanceof RecipeUpdateListener with && with.getRecipeBookComponent().isVisible();
        return bookOpen ? Math.min(screen.getGuiLeft(), (screen.width - RecipeBookComponent.IMAGE_WIDTH) / 2 - 86 - BOOK_TABS) : screen.getGuiLeft();
    }

    private static final int BOOK_TABS = 30;

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        RecipeProgress.forget();
    }

    @SubscribeEvent
    public static void onScreenClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0) {
            return;
        }
        if (event.getScreen() instanceof ChatScreen && TutorialHud.click(event.getMouseX(), event.getMouseY())) {
            event.setCanceled(true);
            return;
        }
        if (!screenControlAt(event.getScreen(), event.getMouseX(), event.getMouseY())
                && TipToast.click(event.getMouseX(), event.getMouseY())) {
            event.setCanceled(true);
        }
    }

    /** A tip drawn over a button or slot must not eat the click meant for it: dismissing the tip loses to the screen. */
    private static boolean screenControlAt(Screen screen, double mouseX, double mouseY) {
        if (screen.getChildAt(mouseX, mouseY).isPresent()) {
            return true;
        }
        return screen instanceof AbstractContainerScreen<?> container && container.getSlotUnderMouse() != null;
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (!TutorialClient.INSTANCE.waitsOn("screen_opened") || event.getNewScreen() == null) {
            return;
        }
        String id = SCREEN_IDS.get(event.getNewScreen().getClass().getSimpleName());
        if (id != null) {
            TutorialClient.report("screen_opened", id);
        }
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof PauseScreen pause) || !pause.showsPauseMenu() || !tracking()) {
            return;
        }
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        Minecraft mc = Minecraft.getInstance();
        List<Component> labels = List.of(Component.translatable("gui.arffornia.tutorial.menu.skip_step"),
                Component.translatable("gui.arffornia.tutorial.pause.previous_step"), Component.translatable("gui.arffornia.tutorial.pause.restart"),
                Component.translatable("gui.arffornia.tutorial.pause.leave"));
        boolean compact = PauseMenuButtons.isCompact(pause);
        int widest = Math.max(110, labels.stream().mapToInt(PauseMenuButtons::widthOf).max().orElseThrow());
        int[] widths = labels.stream().mapToInt(label -> compact ? PauseMenuButtons.widthOf(label) : widest).toArray();
        int left = PauseMenuButtons.MARGIN;
        int bottom = PauseMenuButtons.bottomRow(pause);
        int above = bottom - PauseMenuButtons.HEIGHT - 2;
        event.addListener(Button.builder(labels.get(0), b -> {
            TutorialClient.send(ServerboundTutorialRequestPacket.of(Request.SKIP_STEP));
            mc.setScreen(null);
        }).bounds(left, compact ? PauseMenuButtons.MARGIN : above, widths[0], PauseMenuButtons.HEIGHT).build());
        Button previous = Button.builder(labels.get(1), b -> {
            TutorialClient.send(ServerboundTutorialRequestPacket.of(Request.PREVIOUS_STEP));
            mc.setScreen(null);
        }).bounds(left, compact ? PauseMenuButtons.SECOND_ROW : above - PauseMenuButtons.HEIGHT - 2, widths[1], PauseMenuButtons.HEIGHT).build();
        Button restart = Button.builder(labels.get(2), b -> RestartConfirm.open(pause, step.title(), step.inPlot()))
                .bounds(PauseMenuButtons.fromRight(pause, widths[2]), step.inPlot() && !compact ? above : bottom, widths[2], PauseMenuButtons.HEIGHT).build();
        boolean leads = step.leader().isEmpty();
        previous.active = leads && step.step() > 1;
        restart.active = leads;
        if (!leads) {
            Tooltip leaderOnly = Tooltip.create(Component.translatable("gui.arffornia.tutorial.notice.rewind_leader_only", step.leader()));
            previous.setTooltip(leaderOnly);
            restart.setTooltip(leaderOnly);
        }
        event.addListener(previous);
        event.addListener(restart);
        if (step.inPlot()) {
            event.addListener(Button.builder(labels.get(3), b -> {
                TutorialClient.send(ServerboundTutorialRequestPacket.of(Request.LEAVE));
                mc.setScreen(null);
            }).bounds(PauseMenuButtons.fromRight(pause, widths[3]), compact ? PauseMenuButtons.SECOND_ROW : bottom, widths[3], PauseMenuButtons.HEIGHT).build());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TutorialClient.INSTANCE.reset();
    }
}
