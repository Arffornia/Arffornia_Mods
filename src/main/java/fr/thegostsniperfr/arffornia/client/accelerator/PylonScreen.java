package fr.thegostsniperfr.arffornia.client.accelerator;

import fr.thegostsniperfr.arffornia.client.gui.ToastClearance;
import fr.thegostsniperfr.arffornia.client.gui.ArfButton;
import fr.thegostsniperfr.arffornia.client.gui.ArfKit;
import fr.thegostsniperfr.arffornia.client.gui.ArfTokens;
import fr.thegostsniperfr.arffornia.client.gui.FitScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialPaint;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundConfigurePylonPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The pylon screen (spec 022), opened with the Wrench while sneaking: the pylon's role, its boost level when it is a
 * booster, its colour tag, its ring and its two links, and a button that takes it out of its ring. Every change is
 * sent to the server at once, which checks it and answers with the screen's new state.
 */
public class PylonScreen extends FitScreen {
    private static final int WIDTH = 224;
    private static final int LINE = 12;
    private static final int PANEL_H = 188;

    private ClientboundPylonScreenPacket state;

    private PylonScreen(ClientboundPylonScreenPacket state) {
        super(state.name());
        this.state = state;
    }

    public static void show(ClientboundPylonScreenPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof PylonScreen open && open.state.pos().equals(packet.pos())) {
            open.state = packet;
            open.rebuildWidgets();
        } else {
            minecraft.setScreen(new PylonScreen(packet));
        }
    }

    @Override
    protected ToastClearance.Area panel() {
        return new ToastClearance.Area(left() - ArfKit.PAD, top() - 36, WIDTH + 2 * ArfKit.PAD, PANEL_H);
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - PANEL_H) / 2 + 36;
    }

    @Override
    protected int naturalWidth() {
        return WIDTH + 2 * ArfKit.PAD + 16;
    }

    @Override
    protected int naturalHeight() {
        return PANEL_H + 16;
    }

    @Override
    protected void init() {
        fitInit();
        int x = left();
        int y = top() + 3 * LINE + 8;
        addRenderableWidget(new ArfButton(x, y, WIDTH, ArfKit.BUTTON_H, Component.translatable("gui.arffornia.pylon.role", Component.translatable(state.role().translationKey())),
                ArfKit.Variant.SECONDARY, button -> send(nextRole(), state.boost(), state.colour(), false)));
        y += 24;
        ArfButton less = addRenderableWidget(new ArfButton(x, y, 20, ArfKit.BUTTON_H, Component.translatable("gui.arffornia.pylon.less"), ArfKit.Variant.SECONDARY,
                button -> send(state.role(), state.boost() - 1, state.colour(), false)));
        ArfButton more = addRenderableWidget(new ArfButton(x + WIDTH - 20, y, 20, ArfKit.BUTTON_H, Component.translatable("gui.arffornia.pylon.more"),
                ArfKit.Variant.SECONDARY, button -> send(state.role(), state.boost() + 1, state.colour(), false)));
        boolean booster = state.role() == PylonRole.BOOSTER;
        less.active = booster && state.boost() > PylonBlockEntity.MIN_BOOST;
        more.active = booster && state.boost() < PylonBlockEntity.MAX_BOOST;
        y += 24;
        DyeColor colour = DyeColor.byId(state.colour());
        addRenderableWidget(new ArfButton(x, y, WIDTH, ArfKit.BUTTON_H, Component.translatable("gui.arffornia.pylon.colour",
                Component.translatable("color.minecraft." + colour.getName())), ArfKit.Variant.SECONDARY,
                button -> send(state.role(), state.boost(), (state.colour() + 1) % 16, false)));
        y += 32;
        Component unlinkLabel = Component.translatable("gui.arffornia.pylon.unlink");
        int unlinkW = Math.max(WIDTH / 2 - 4, ArfKit.buttonWidth(unlinkLabel));
        ArfButton unlink = addRenderableWidget(new ArfButton(x, y, unlinkW, ArfKit.BUTTON_H, unlinkLabel,
                ArfKit.Variant.GHOST, button -> send(state.role(), state.boost(), state.colour(), true)));
        unlink.active = state.injector().isPresent();
        addRenderableWidget(new ArfButton(x + unlinkW + 8, y, WIDTH - unlinkW - 8, ArfKit.BUTTON_H, CommonComponents.GUI_DONE, ArfKit.Variant.PRIMARY,
                button -> onClose()));
    }

    private PylonRole nextRole() {
        PylonRole[] roles = PylonRole.values();
        for (int step = 1; step <= roles.length; step++) {
            PylonRole candidate = roles[(state.role().ordinal() + step) % roles.length];
            if (state.isUnlocked(candidate)) {
                return candidate;
            }
        }
        return state.role();
    }

    private void send(PylonRole role, int boost, int colour, boolean unlink) {
        PacketDistributor.sendToServer(new ServerboundConfigurePylonPacket(state.pos(), role, boost, colour, unlink));
    }

    @Override
    protected void fitRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        ArfKit.panel(graphics, x - ArfKit.PAD, y - 36, WIDTH + 2 * ArfKit.PAD, PANEL_H);
        ArfKit.header(graphics, x, y - 28, WIDTH, title, null);
        ArfKit.text(graphics, ArfKit.fit(ring(), ArfKit.Font.UI, ArfKit.BODY, WIDTH), ArfKit.Font.UI, ArfKit.BODY, x, y, ArfTokens.TEXT,
                TutorialPaint.Align.LEFT);
        ArfKit.text(graphics, ArfKit.fit(links(), ArfKit.Font.BODY, ArfKit.CAPTION, WIDTH), ArfKit.Font.BODY, ArfKit.CAPTION, x, y + LINE,
                ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        ArfKit.text(graphics, ArfKit.fit(Component.translatable("gui.arffornia.pylon.max_bend", state.maxBend()), ArfKit.Font.BODY, ArfKit.CAPTION, WIDTH),
                ArfKit.Font.BODY, ArfKit.CAPTION, x, y + 2 * LINE, ArfTokens.TEXT_MUTED, TutorialPaint.Align.LEFT);
        int boostY = top() + 3 * LINE + 8 + 24;
        Component boost = state.role() == PylonRole.BOOSTER
                ? Component.translatable("gui.arffornia.pylon.boost", state.boost(), PylonBlockEntity.MAX_BOOST)
                : Component.translatable("gui.arffornia.pylon.boost_booster_only");
        ArfKit.centredText(graphics, ArfKit.fit(boost, ArfKit.Font.UI, ArfKit.BODY, WIDTH - 56), ArfKit.Font.UI, ArfKit.BODY, width / 2f, boostY,
                ArfKit.BUTTON_H, state.role() == PylonRole.BOOSTER ? ArfTokens.TEXT : ArfTokens.TEXT_MUTED, TutorialPaint.Align.CENTER);
        for (var renderable : renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    private Component ring() {
        if (state.injector().isEmpty()) {
            return Component.translatable("gui.arffornia.pylon.no_ring");
        }
        BlockPos injector = state.injector().get();
        return Component.translatable("gui.arffornia.pylon.ring", injector.getX(), injector.getY(), injector.getZ());
    }

    private Component links() {
        if (state.neighbours().size() < 2) {
            return Component.translatable("gui.arffornia.pylon.no_links");
        }
        BlockPos before = state.neighbours().get(0);
        BlockPos after = state.neighbours().get(1);
        return Component.translatable("gui.arffornia.pylon.links", before.getX(), before.getY(), before.getZ(), after.getX(), after.getY(), after.getZ());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
