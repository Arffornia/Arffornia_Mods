package fr.thegostsniperfr.arffornia.client.accelerator;

import fr.thegostsniperfr.arffornia.machine.accelerator.PylonBlockEntity;
import fr.thegostsniperfr.arffornia.machine.accelerator.PylonRole;
import fr.thegostsniperfr.arffornia.network.ClientboundPylonScreenPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundConfigurePylonPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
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
public class PylonScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int LINE = 12;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFFA0A0A0;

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

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return height / 2 - 70;
    }

    @Override
    protected void init() {
        int x = left();
        int y = top() + 4 * LINE + 6;
        addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.pylon.role", Component.translatable(state.role().translationKey())),
                button -> send(nextRole(), state.boost(), state.colour(), false)).bounds(x, y, WIDTH, 20).build());
        y += 24;
        Button less = addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.pylon.less"), button -> send(state.role(), state.boost() - 1, state.colour(), false))
                .bounds(x, y, 20, 20).build());
        Button more = addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.pylon.more"), button -> send(state.role(), state.boost() + 1, state.colour(), false))
                .bounds(x + WIDTH - 20, y, 20, 20).build());
        boolean booster = state.role() == PylonRole.BOOSTER;
        less.active = booster && state.boost() > PylonBlockEntity.MIN_BOOST;
        more.active = booster && state.boost() < PylonBlockEntity.MAX_BOOST;
        y += 24;
        DyeColor colour = DyeColor.byId(state.colour());
        addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.pylon.colour", Component.translatable("color.minecraft." + colour.getName())),
                button -> send(state.role(), state.boost(), (state.colour() + 1) % 16, false)).bounds(x, y, WIDTH, 20).build());
        y += 24;
        Button unlink = addRenderableWidget(Button.builder(Component.translatable("gui.arffornia.pylon.unlink"),
                button -> send(state.role(), state.boost(), state.colour(), true)).bounds(x, y, WIDTH / 2 - 2, 20).build());
        unlink.active = state.injector().isPresent();
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(x + WIDTH / 2 + 2, y, WIDTH / 2 - 2, 20).build());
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left();
        int y = top();
        graphics.drawCenteredString(font, title, width / 2, y - LINE - 4, 0xFFFFFFFF);
        graphics.drawString(font, ring(), x, y, TEXT);
        graphics.drawString(font, links(), x, y + LINE, MUTED);
        graphics.drawString(font, Component.translatable("gui.arffornia.pylon.max_bend", state.maxBend()), x, y + 2 * LINE, MUTED);
        int boostY = top() + 4 * LINE + 6 + 24 + 6;
        Component boost = state.role() == PylonRole.BOOSTER
                ? Component.translatable("gui.arffornia.pylon.boost", state.boost(), PylonBlockEntity.MAX_BOOST)
                : Component.translatable("gui.arffornia.pylon.boost_booster_only");
        graphics.drawCenteredString(font, boost, width / 2, boostY, state.role() == PylonRole.BOOSTER ? TEXT : MUTED);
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
