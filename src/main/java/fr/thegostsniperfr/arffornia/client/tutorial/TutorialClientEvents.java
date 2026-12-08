package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.ClientConfig;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.Map;

/** Wires the tutorial client into the game: keys, ticks, the HUD, the world and screen highlights, the pause menu. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class TutorialClientEvents {
    /** Screens a step can wait on ({@code screen_opened}), by class name: some are not visible from here. */
    private static final Map<String, String> SCREEN_IDS = Map.of(
            "WebProgressionScreen", "viewer",
            "SpaceElevatorScreen", "space_elevator",
            "CrafterScreen", "crafter",
            "MachineScreen", "machine",
            "AchievementsScreen", "achievements",
            "InventoryScreen", "inventory",
            "CraftingScreen", "crafting_table");

    private static int hintHeld;
    private static boolean skipSent;

    private TutorialClientEvents() {
    }

    private static boolean tracking() {
        ClientboundTutorialStepPacket step = TutorialClient.INSTANCE.step();
        return step != null && step.visible();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        TutorialClient.INSTANCE.tick(mc);
        TutorialHighlights.tick(mc);
        TutorialTrail.tick(mc);
        if (TutorialCamera.active()) {
            while (mc.options.keyJump.consumeClick()) {
                TutorialCamera.stop(true);
            }
            return;
        }
        while (TutorialKeys.MENU.consumeClick()) {
            TutorialMenuScreen.open("");
        }
        while (TutorialKeys.HINT.consumeClick()) {
            // The press is read from isDown below: a short press toggles, a long one skips.
        }
        if (TutorialKeys.HINT.isDown() && mc.screen == null) {
            hintHeld++;
            if (hintHeld >= TutorialKeys.HOLD_TO_SKIP_TICKS && !skipSent && tracking()) {
                skipSent = true;
                TutorialClient.request(Request.SKIP_STEP, "");
            }
        } else {
            if (hintHeld > 0 && hintHeld < TutorialKeys.HOLD_TO_SKIP_TICKS && tracking()) {
                ClientConfig.TUTORIAL_COMPACT.set(!ClientConfig.TUTORIAL_COMPACT.get());
            }
            hintHeld = 0;
            skipSent = false;
        }
    }

    static float holdProgress() {
        return hintHeld <= 2 || skipSent ? 0 : Math.min(1, hintHeld / (float) TutorialKeys.HOLD_TO_SKIP_TICKS);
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
        if (TutorialCamera.active() && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true);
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
        if (!mc.options.hideGui && (mc.screen == null || mc.screen instanceof ChatScreen)) {
            TutorialTrail.renderPointer(event.getGuiGraphics(), mc);
            TutorialHud.render(event.getGuiGraphics(), holdProgress());
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        TutorialHighlights.renderWorld(event);
        TutorialTrail.render(event);
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (screen instanceof AbstractContainerScreen<?> && TutorialHighlights.hasScreenHighlight(screen)) {
            var g = event.getGuiGraphics();
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            TutorialHighlights.renderScreen(screen, g);
            TutorialHud.render(g, 0);
            g.pose().popPose();
        }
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
        int y = event.getScreen().height - 48;
        event.addListener(Button.builder(Component.translatable("gui.arffornia.tutorial.menu.skip_step"), b -> {
            TutorialClient.send(ServerboundTutorialRequestPacket.of(Request.SKIP_STEP));
            Minecraft.getInstance().setScreen(null);
        }).bounds(6, y, 110, 20).build());
        if (TutorialClient.INSTANCE.step().inPlot()) {
            event.addListener(Button.builder(Component.translatable("gui.arffornia.tutorial.pause.leave"), b -> {
                TutorialClient.send(ServerboundTutorialRequestPacket.of(Request.LEAVE));
                Minecraft.getInstance().setScreen(null);
            }).bounds(6, y - 22, 110, 20).build());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TutorialClient.INSTANCE.reset();
    }
}
