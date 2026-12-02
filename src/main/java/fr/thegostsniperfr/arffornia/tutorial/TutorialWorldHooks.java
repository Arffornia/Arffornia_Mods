package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** The server side of {@code power_on}: it lights its group of lamps in the plot; the client may add its own effects on top. */
public final class TutorialWorldHooks implements TutorialHooks {
    public static final TutorialWorldHooks INSTANCE = new TutorialWorldHooks();

    private TutorialWorldHooks() {
    }

    @Override
    public void clientAction(ServerPlayer player, @Nullable TutorialSession session, TutorialAction action) {
        if ("power_on".equals(action.type()) && session != null && session.plot() instanceof PlotAllocator.Plot plot) {
            PlotMarkers.powerOn(plot.level(), plot.group(action.string("group")));
        }
    }
}
