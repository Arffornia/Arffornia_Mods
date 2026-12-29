package fr.thegostsniperfr.arffornia.client.rocket;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import fr.thegostsniperfr.arffornia.network.ClientboundFarLaunchPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundSiteNoticePacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTeamNewsPacket;
import fr.thegostsniperfr.arffornia.rocket.RocketMotion;
import fr.thegostsniperfr.arffornia.rocket.RocketShow;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.List;
import java.util.IdentityHashMap;
import java.util.Comparator;
import java.util.Collection;
import net.minecraft.client.player.LocalPlayer;
import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;
import fr.thegostsniperfr.arffornia.block.entity.SpaceElevatorBlockEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * The rockets on the client: turns each known site's record and the world clock into a moment once per frame, and
 * draws it. Nothing is simulated, so joining, reloading or lagging needs no special case.
 */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
public final class RocketClient {
    private static final Map<SpaceElevatorBlockEntity, RocketView> sites = new IdentityHashMap<>();
    /** Elevators seen as a kit, not built yet. */
    private static final Set<SpaceElevatorBlockEntity> kits = new HashSet<>();
    private static long lastDust;
    private static long lastSoundTick;
    /** A rocket only this client sees (the benchmark); it hides the others. */
    @Nullable
    private static RocketView local;
    /** The clock of a film being made, or not a number. */
    static double filmClock = Double.NaN;
    private static double smoothTick;
    private static long lastFrame;

    private RocketClient() {
    }

    @EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        static void onShaders(RegisterShadersEvent event) throws IOException {
            RocketRenderer.registerShaders(event);
        }

        @SubscribeEvent
        static void onSetup(FMLClientSetupEvent event) {
            ClientboundSiteNoticePacket.showWith(SiteToast::show);
            ClientboundTeamNewsPacket.showWith(SiteToast::show);
            ClientboundFarLaunchPacket.showWith(FarLaunches::add);
        }
    }

    static Collection<RocketView> sites() {
        return local != null ? List.of(local) : sites.values();
    }

    /** The nearest rocket to the player, or the nearest one in flight. */
    @Nullable
    static RocketView nearest(boolean flyingOnly) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : sites().stream().filter(site -> site.phase >= ElevatorPhases.LAST && (!flyingOnly || site.flying()))
                .min(Comparator.comparingDouble(site -> site.centre.distanceToSqr(player.position()))).orElse(null);
    }

    /** The nearest rocket whose lever was pulled, in the air or not yet. */
    @Nullable
    static RocketView nearestLaunch() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : sites().stream().filter(site -> site.phase >= ElevatorPhases.LAST && site.launching())
                .min(Comparator.comparingDouble(site -> site.centre.distanceToSqr(player.position()))).orElse(null);
    }

    /** A rocket this client knows is leaving, in the air or coming back. */
    public static boolean isLaunching() {
        return nearestLaunch() != null;
    }

    /** The guided view is on: the tutorial card and the goal line step aside. */
    public static boolean followsLaunch() {
        return RocketCamera.active();
    }

    /** The player pressed Launch: they watch the flight as soon as the server lets it go. */
    public static void watchNextLaunch() {
        RocketCamera.joinNextLaunch();
    }

    static void playLocally(@Nullable RocketView shown) {
        local = shown;
    }

    static double clock() {
        return Double.isNaN(filmClock) ? smoothTick / 20 : filmClock;
    }

    /** A portal or a reconnection: the rockets of the world left behind stay there. */
    @SubscribeEvent
    static void onWorldLeft(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            SpaceElevatorBlockEntity.forgetClientElevators();
            sites.clear();
        }
    }

    @SubscribeEvent
    static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        sites.clear();
        FarLaunches.clear();
        local = null;
        smoothTick = 0;
    }

    /** Dust at the sides of the pad, never before the console, and the sound of masonry while a build step comes up. */
    private static void dust(RocketView site, long tick) {
        lastDust = tick;
        ClientLevel level = Minecraft.getInstance().level;
        for (int i = 0; i < 5; i++) {
            double along = level.random.nextDouble() * 18 - 9, side = level.random.nextBoolean() ? 9 : -9;
            Vec3 at = i == 0 ? site.toWorld(along, 0.4, -9) : site.toWorld(side, 0.4, along);
            level.addParticle(ParticleTypes.POOF, at.x, at.y, at.z, 0, 0.04, 0);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE_BRICKS.defaultBlockState()), at.x, at.y, at.z, 0, 0.3, 0);
        }
        if (tick % 8 == 0) {
            level.playLocalSound(site.centre.x, site.centre.y, site.centre.z, tick % 16 == 0 ? SoundEvents.STONE_PLACE : SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 3, 0.6F, false);
        }
    }

    private static void moments(double tick, float elapsed) {
        long gameTick = Minecraft.getInstance().level.getGameTime();
        boolean isNewTick = gameTick != lastSoundTick;
        lastSoundTick = gameTick;
        Set<SpaceElevatorBlockEntity> known = SpaceElevatorBlockEntity.clientElevators();
        // The game drops a whole level without telling its block entities.
        known.removeIf(elevator -> elevator.getLevel() != Minecraft.getInstance().level);
        sites.keySet().removeIf(elevator -> !known.contains(elevator));
        kits.retainAll(known);
        for (SpaceElevatorBlockEntity elevator : known) {
            if (elevator.builtPhase() > ElevatorPhases.KIT) {
                RocketView site = sites.computeIfAbsent(elevator, at -> new RocketView(at.getBlockPos(), at.facing()));
                if (kits.remove(elevator)) {
                    site.built();
                }
                double before = site.seconds;
                site.moment(elevator, tick, clock(), elapsed);
                RocketSounds.play(site, before, isNewTick);
                if (site.isRising() && (long) tick != lastDust) {
                    dust(site, (long) tick);
                }
            } else {
                kits.add(elevator);
                sites.remove(elevator);
            }
        }
        FarLaunches.moments(tick, clock(), isNewTick);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float elapsed = Math.min(1, (now - lastFrame) / 1e9F);
        lastFrame = now;
        RocketBench.frame();
        RocketFilmRun.frame();
        RocketTimers.beginFrame();
        if (mc.level == null) {
            return;
        }
        // The server corrects the world clock once a second; easing hides the small steps, a real jump is taken at once.
        double tick = mc.level.getGameTime() + (double) event.getPartialTick().getGameTimeDeltaPartialTick(false);
        smoothTick += mc.isPaused() ? 0 : elapsed * 20;
        smoothTick = Math.abs(tick - smoothTick) > 10 ? tick : smoothTick + (tick - smoothTick) * Math.min(1, elapsed * 2);
        if (local == null) {
            moments(smoothTick, elapsed);
        }
        RocketQuality.watch(elapsed, nearest(true) != null || !FarLaunches.shown().isEmpty());
        RocketCamera.frame();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onFrameEnd(RenderFrameEvent.Post event) {
        RocketTimers.endFrame();
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        boolean solid = event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        Minecraft mc = Minecraft.getInstance();
        if (!solid && event.getStage() != glowStage() || mc.level == null || hidden) {
            return;
        }
        if (local == null && !FarLaunches.shown().isEmpty()) {
            if (solid) {
                FarLaunches.drawSolid(event, clock());
            } else {
                FarLaunches.drawGlow(event, clock());
            }
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        if (sites().isEmpty()) {
            return;
        }
        Matrix4f projection = event.getProjectionMatrix();
        if (solid) {
            RocketRenderer.drawSolid(mc.level, sites(), event.getCamera().getPosition(), event.getModelViewMatrix(), projection, event.getFrustum(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false), clock());
        } else {
            sites().stream().filter(site -> site.phase >= ElevatorPhases.LAST).forEach(site -> RocketRenderer.drawGlow(site, projection, clock()));
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /**
     * The flames and halos leave no depth behind them, so whatever is drawn later covers them: the clouds, drawn after the
     * particles, showed as grey-blue rectangles in front of a flame. The game's own layers of the "fabulous" graphics and
     * shader packs are put together before the weather's stage ends, and need the earlier one.
     */
    private static RenderLevelStageEvent.Stage glowStage() {
        return Minecraft.useShaderTransparency() || RocketShaderPacks.inUse() ? RenderLevelStageEvent.Stage.AFTER_PARTICLES : RenderLevelStageEvent.Stage.AFTER_WEATHER;
    }

    /** Where the kit in hand would put the first site: green when it fits, red when it does not. */
    public static void ghost(RenderLevelStageEvent event, BlockPos controller, Direction facing, boolean fits) {
        RocketView site = new RocketView(controller, facing);
        site.moment(RocketShow.held(RocketShow.Size.ORDINARY, 0, -RocketMotion.LOADING - 1), 0);
        RocketRenderer.drawGhost(site, event.getCamera().getPosition(), event.getModelViewMatrix(), event.getProjectionMatrix(), event.getFrustum(),
                fits ? new Vector3f(0.4F, 1, 0.45F) : new Vector3f(1, 0.3F, 0.3F));
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /** Measures the same view without the show. */
    static boolean hidden;
}
