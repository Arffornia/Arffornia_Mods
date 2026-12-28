package fr.thegostsniperfr.arffornia.client.rocket;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import fr.thegostsniperfr.arffornia.network.ClientboundFarLaunchPacket;
import fr.thegostsniperfr.arffornia.rocket.FarView;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Launches of sites this client does not have: what flies is drawn by {@link RocketRenderer} like any other rocket, through
 * {@link FarView#lens}. A site that comes into view takes over, and gives the flight back when the player leaves it.
 */
final class FarLaunches {
    /** Seconds after the lift-off for which a player who looks elsewhere is still told. */
    private static final double TOLD_UNTIL = 3;
    private static final int TICKS_PER_HINT = 20;

    private record Flight(ClientboundFarLaunchPacket launch, ClientLevel level, RocketView view) {
    }

    private static final List<Flight> flights = new ArrayList<>();
    private static List<RocketView> shown = List.of();

    private FarLaunches() {
    }

    static void add(ClientboundFarLaunchPacket launch) {
        flights.removeIf(flight -> flight.launch().post().equals(launch.post()));
        flights.add(new Flight(launch, Minecraft.getInstance().level, new RocketView(launch.post(), launch.facing())));
    }

    static List<RocketView> shown() {
        return shown;
    }

    static void clear() {
        flights.clear();
        shown = List.of();
    }

    /** Works out this frame's moment of each flight. */
    static void moments(double tick, double clock, boolean isNewTick) {
        if (flights.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        flights.removeIf(flight -> flight.level() != mc.level || isOver(flight.launch(), tick));
        Set<Object> near = SpaceElevatorBlockEntity.clientElevators().stream().map(SpaceElevatorBlockEntity::getBlockPos).collect(Collectors.toSet());
        List<RocketView> now = new ArrayList<>();
        for (Flight flight : flights) {
            RocketView view = flight.view();
            if (near.contains(flight.launch().post())) {
                continue;
            }
            double before = view.seconds;
            view.fromAfar(flight.launch().show(), flight.launch().colour(), tick, clock);
            RocketSounds.play(view, before, isNewTick);
            if (isNewTick && mc.level.getGameTime() % TICKS_PER_HINT == 0) {
                hint(mc, flight.launch(), view);
            }
            if (FarView.isShown(view.timing, view.seconds)) {
                now.add(view);
            }
        }
        shown = now;
    }

    private static boolean isOver(ClientboundFarLaunchPacket launch, double tick) {
        double seconds = launch.show().seconds(tick);
        return seconds >= FarView.lastSecond(launch.show().timing()) || seconds < -RocketMotion.LOADING - 1;
    }

    /** One quiet line, until the player looks that way. */
    private static void hint(Minecraft mc, ClientboundFarLaunchPacket launch, RocketView view) {
        LocalPlayer player = mc.player;
        if (player == null || view.seconds < 0 || view.seconds > view.timing.liftoff + TOLD_UNTIL) {
            return;
        }
        FarView.Side side = FarView.side(player.getYRot(), view.centre.x - player.getX(), view.centre.z - player.getZ());
        if (side != FarView.Side.AHEAD) {
            Object team = launch.team().isEmpty() ? Component.translatable("hint.arffornia.far_launch.someone") : launch.team();
            mc.gui.setOverlayMessage(Component.translatable("hint.arffornia.far_launch." + side.name().toLowerCase(Locale.ROOT), team), false);
        }
    }

    static void drawSolid(RenderLevelStageEvent event, double clock) {
        Vec3 camera = event.getCamera().getPosition();
        through(event, lens -> {
            Frustum frustum = new Frustum(event.getModelViewMatrix(), lens);
            frustum.prepare(camera.x, camera.y, camera.z);
            RocketRenderer.drawSolid(Minecraft.getInstance().level, shown, camera, event.getModelViewMatrix(), lens, frustum, event.getPartialTick().getGameTimeDeltaPartialTick(false), clock);
        });
    }

    static void drawGlow(RenderLevelStageEvent event, double clock) {
        through(event, lens -> shown.forEach(view -> RocketRenderer.drawGlow(view, lens, clock)));
    }

    /** The game cuts everything off at four view distances, and the land must hide a rocket that is always behind it. */
    private static void through(RenderLevelStageEvent event, Consumer<Matrix4f> drawing) {
        Vec3 camera = event.getCamera().getPosition();
        double nearest = shown.stream().mapToDouble(view -> Math.hypot(view.centre.x - camera.x, view.centre.z - camera.z)).min().orElse(FarView.RANGE);
        Matrix4f lens = FarView.lens(event.getProjectionMatrix(), nearest), before = RenderSystem.getProjectionMatrix();
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(lens, sorting);
        GL11.glDepthRange(FarView.depthFrom(Minecraft.getInstance().gameRenderer.getDepthFar()), 1);
        try {
            drawing.accept(lens);
        } finally {
            GL11.glDepthRange(0, 1);
            RenderSystem.setProjectionMatrix(before, sorting);
        }
    }
}
