package fr.thegostsniperfr.arffornia.client.web;

import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import land.webgui.browser.WebBrowser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Shows the warm progression page full screen and forwards mouse and keyboard to it; an error with Retry when the
 * website cannot be reached (an already loaded page stays, with an offline badge); an error when the browser runtime failed.
 */
public final class WebProgressionScreen extends Screen {
    private static final int RETRY_MIN_WIDTH = 80;
    private static final int MARGIN = 6;
    private static final int MESSAGE_MAX_WIDTH = 300;

    /** Set only by {@link #forTests}: a fixed state, without the browser. */
    @Nullable private final ProgressionViewState forced;
    private long loadingSince;
    private ArfButton retry;

    WebProgressionScreen() {
        this(null);
    }

    private WebProgressionScreen(@Nullable ProgressionViewState forced) {
        super(Component.translatable("screen.arffornia.progression"));
        this.forced = forced;
    }

    /** For the GUI lint: the unavailable or offline state with no browser. */
    public static WebProgressionScreen forTests(boolean offline) {
        return new WebProgressionScreen(offline ? ProgressionViewState.OFFLINE : ProgressionViewState.UNAVAILABLE);
    }

    @Override
    protected void init() {
        Component label = Component.translatable("gui.arffornia.progression.retry");
        int retryWidth = Math.max(RETRY_MIN_WIDTH, ArfKit.buttonWidth(label));
        retry = addRenderableWidget(new ArfButton((width - retryWidth) / 2, height / 2 + 24, retryWidth, ArfKit.BUTTON_H, label,
                ArfKit.Variant.PRIMARY, button -> {
                    if (WebProgression.retry()) {
                        loadingSince = System.currentTimeMillis();
                    }
                }));
        retry.visible = false;
        if (loadingSince == 0) {
            loadingSince = System.currentTimeMillis();
        }
        if (forced != null || !WebProgression.usable()) {
            return;
        }
        if (WebProgression.shown()) {
            loadingSince = System.currentTimeMillis();
        }
    }

    private ProgressionViewState state() {
        if (forced != null) {
            return forced;
        }
        if (!WebProgression.runtimeReady()) {
            loadingSince = System.currentTimeMillis();
        }
        return WebProgression.state(System.currentTimeMillis() - loadingSince);
    }

    /** The Retry button takes the input; the page gets none. */
    private boolean showsRetry() {
        return (forced != null || WebProgression.usable()) && state() == ProgressionViewState.UNAVAILABLE;
    }

    @Override
    public void removed() {
        if (forced == null) {
            WebProgression.hidden();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        retry.visible = false;
        if (forced != null) {
            renderState(graphics, null, forced, mouseX, mouseY, partialTick);
            return;
        }
        if (!WebProgression.usable()) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
            drawWrapped(graphics, Component.translatable("gui.arffornia.progression.browser_failed"), height / 2 - 20, 0xFF5555);
            drawWrapped(graphics, Component.translatable("gui.arffornia.progression.browser_failed.hint"), height / 2 + 6, 0xAAAAAA);
            return;
        }
        WebBrowser browser = WebProgression.browser();
        ResourceLocation texture = browser != null && browser.isTextureReady() ? browser.getTextureIdentifier() : null;
        renderState(graphics, texture, state(), mouseX, mouseY, partialTick);
    }

    private void renderState(GuiGraphics graphics, @Nullable ResourceLocation texture, ProgressionViewState state, int mouseX, int mouseY, float partialTick) {
        switch (state) {
            case UNAVAILABLE -> {
                super.renderBackground(graphics, mouseX, mouseY, partialTick);
                drawUnavailable(graphics);
                retry.visible = true;
                retry.active = forced != null || WebProgression.canRetry();
                retry.render(graphics, mouseX, mouseY, partialTick);
            }
            case READY, OFFLINE -> {
                if (texture != null) {
                    graphics.blit(texture, 0, 0, 0.0f, 0.0f, width, height, width, height);
                } else {
                    super.renderBackground(graphics, mouseX, mouseY, partialTick);
                }
                if (state == ProgressionViewState.OFFLINE) {
                    Component badge = Component.translatable("gui.arffornia.progression.offline");
                    ArfKit.badge(graphics, badge, width - MARGIN - ArfKit.badgeWidth(badge), MARGIN, ArfTokens.STATE_WARNING);
                }
            }
            case LOADING -> {
                super.renderBackground(graphics, mouseX, mouseY, partialTick);
                graphics.drawCenteredString(font, Component.translatable("gui.arffornia.loading"), width / 2, height / 2, 0xFFFFFF);
            }
        }
    }

    /** The message and the Retry button on a panel: the blurred world behind is too light for text. */
    private void drawUnavailable(GuiGraphics graphics) {
        int pad = ArfTokens.SPACE_3;
        int textWidth = Math.min(MESSAGE_MAX_WIDTH, width - 2 * MARGIN - 2 * pad);
        var lines = font.split(Component.translatable("gui.arffornia.progression.unavailable"), textWidth);
        int widest = retry.getWidth();
        for (FormattedCharSequence line : lines) {
            widest = Math.max(widest, font.width(line));
        }
        int lineStep = font.lineHeight + 2;
        int panelWidth = widest + 2 * pad;
        int panelHeight = pad + lines.size() * lineStep + ArfTokens.SPACE_2 + retry.getHeight() + pad;
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;
        ArfKit.panel(graphics, x, y, panelWidth, panelHeight);
        int lineY = y + pad;
        for (FormattedCharSequence line : lines) {
            graphics.drawCenteredString(font, line, width / 2, lineY, ArfTokens.TEXT);
            lineY += lineStep;
        }
        retry.setPosition((width - retry.getWidth()) / 2, lineY + ArfTokens.SPACE_2);
    }

    private void drawWrapped(GuiGraphics graphics, Component text, int top, int color) {
        int y = top;
        for (FormattedCharSequence line : font.split(text, Math.max(40, width - 40))) {
            graphics.drawCenteredString(font, line, width / 2, y, color);
            y += font.lineHeight + 2;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    private int pixelX(double guiX) {
        return (int) Math.round(guiX * Minecraft.getInstance().getWindow().getWidth() / Math.max(1, width));
    }

    private int pixelY(double guiY) {
        return (int) Math.round(guiY * Minecraft.getInstance().getWindow().getHeight() / Math.max(1, height));
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        WebBrowser browser = WebProgression.browser();
        if (browser != null) {
            browser.sendMouseMove(pixelX(mouseX), pixelY(mouseY));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (showsRetry()) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        WebBrowser browser = WebProgression.browser();
        if (browser != null) {
            browser.sendMousePress(pixelX(mouseX), pixelY(mouseY), button);
            browser.setFocus(true);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (showsRetry()) {
            return super.mouseReleased(mouseX, mouseY, button);
        }
        WebBrowser browser = WebProgression.browser();
        if (browser != null) {
            browser.sendMouseRelease(pixelX(mouseX), pixelY(mouseY), button);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseMoved(mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        WebBrowser browser = WebProgression.browser();
        if (browser != null) {
            browser.sendMouseWheel(pixelX(mouseX), pixelY(mouseY), scrollY, 0);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || showsRetry()) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        WebBrowser browser = WebProgression.browser();
        if (browser != null && !WebProgression.sendPrintableKey(browser, true, keyCode, scanCode, modifiers)) {
            browser.sendKeyPress(keyCode, scanCode, modifiers);
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        WebBrowser browser = WebProgression.browser();
        long window = Minecraft.getInstance().getWindow().getWindow();
        boolean controlKeyDown = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
        int held = PageKeys.modifiersAfterRelease(keyCode, modifiers, controlKeyDown);
        if (browser != null && !WebProgression.sendPrintableKey(browser, false, keyCode, scanCode, held)) {
            browser.sendKeyRelease(keyCode, scanCode, held);
        }
        return true;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        WebBrowser browser = WebProgression.browser();
        if (browser != null) {
            browser.sendKeyTyped(codePoint, modifiers);
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
