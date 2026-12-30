package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.config.TutorialConfig;
import fr.thegostsniperfr.arffornia.metrics.ArfforniaMetrics;
import fr.thegostsniperfr.arffornia.progression.ModAttachments;
import fr.thegostsniperfr.arffornia.shop.LootStash;
import fr.thegostsniperfr.arffornia.tutorial.gate.GateCountdowns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import fr.thegostsniperfr.arffornia.progression.Progressions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * The plots of the tutorial dimension (spec 023 The tutorial space, Concurrency): one per session, on a grid 1,024
 * blocks apart, at most {@code maxPlots} at once, a queue when they are all busy, a warm pool for the base tutorial.
 * Every state change happens on the server thread, so two sessions can never get the same plot.
 */
public final class PlotAllocator implements TutorialSpaces {
    public static final int SPACING = 1024;
    public static final Vec3i MAX_SIZE = new Vec3i(48, 24, 48);
    static final int MARGIN = 8;
    static final int BASE_Y = 64;
    static final int OFFER_TICKS = 30 * 20;
    static final int LAYERS_PER_TICK = 2;
    static final int ISOLATION_TICKS = 10;
    private static final int WAY_HOME_TICKS = 10;
    private static final int WAY_HOME_RADIUS = 3;
    private static final TicketType<ChunkPos> WAY_HOME =
            TicketType.create("arffornia_way_home", Comparator.comparingLong(ChunkPos::toLong), 10 * WAY_HOME_TICKS);
    public static final ResourceLocation WARM_TUTORIAL = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "new_player");
    private static final int CLEAR_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    /** Players the allocator is moving right now: the only ones allowed through the dimension's border. */
    private static final Set<UUID> SANCTIONED = new HashSet<>();

    public enum State {
        FREE,
        PASTING,
        READY,
        IN_USE,
        /** Its members all disconnected: kept for them a while, then reset. */
        HELD,
        RESETTING
    }

    public final class Plot implements TutorialSpaces.Plot {
        private final int index;
        private final BlockPos origin;
        private State state = State.FREE;
        @Nullable
        private ResourceLocation template;
        private Vec3i size = Vec3i.ZERO;
        private BlockPos spawn;
        private float spawnYaw = Float.NaN;
        private Map<String, List<BlockPos>> groups = Map.of();
        private Optional<BlockPos> tower = Optional.empty();
        @Nullable
        private TutorialSession session;
        /** The waiting player this plot is being prepared or offered for. */
        @Nullable
        private UUID reservedFor;
        private long offerUntil = -1;
        @Nullable
        private UUID heldFor;
        private long heldUntil;
        private int nextLayer = -1;

        Plot(int index) {
            this.index = index;
            this.origin = new BlockPos(SPACING * (index + 1), BASE_Y, SPACING * row);
            this.spawn = origin.above();
        }

        @Override
        public int index() {
            return index;
        }

        @Override
        public BlockPos origin() {
            return origin;
        }

        @Override
        public ServerLevel level() {
            return PlotAllocator.this.level();
        }

        @Override
        public Optional<BlockPos> tower() {
            return tower;
        }

        public State state() {
            return state;
        }

        @Nullable
        public TutorialSession session() {
            return session;
        }

        @Nullable
        public ResourceLocation template() {
            return template;
        }

        public BlockPos spawn() {
            return spawn;
        }

        /** The lamps of a {@code power:<group>} marker of the template, lit by the {@code power_on} action. */
        public List<BlockPos> group(String name) {
            return groups.getOrDefault(name, List.of());
        }

        /** The box a member must stay in: the largest template and a margin around it. */
        public AABB bounds() {
            return new AABB(origin.getX() - MARGIN, origin.getY() - MARGIN, origin.getZ() - MARGIN,
                    origin.getX() + MAX_SIZE.getX() + MARGIN, origin.getY() + MAX_SIZE.getY() + 2 * MARGIN, origin.getZ() + MAX_SIZE.getZ() + MARGIN);
        }
    }

    private static final class Waiting {
        final UUID player;
        final ResourceLocation tutorial;
        final String entry;
        /** A plot was free when they asked: they go in as soon as it is pasted, with no card. */
        final boolean direct;

        Waiting(UUID player, ResourceLocation tutorial, String entry, boolean direct) {
            this.player = player;
            this.tutorial = tutorial;
            this.entry = entry;
            this.direct = direct;
        }
    }

    private final MinecraftServer server;
    private final int row;
    private final IntSupplier maxPlots;
    private final IntSupplier warmPlots;
    private final List<Plot> plots = new ArrayList<>();
    private final List<Waiting> queue = new ArrayList<>();
    private long ticks;
    private int offlineHoldTicks = 2 * 60 * 20;

    /** {@code row} places the grid on its own line of the dimension, so test allocators never meet the real one. */
    public PlotAllocator(MinecraftServer server, int row, IntSupplier maxPlots, IntSupplier warmPlots) {
        this.server = server;
        this.row = row;
        this.maxPlots = maxPlots;
        this.warmPlots = warmPlots;
    }

    @Nullable
    private static PlotAllocator current;

    /** The server's allocator, from server start to stop. */
    public static Optional<PlotAllocator> current() {
        return Optional.ofNullable(current);
    }

    static void start(MinecraftServer server) {
        current = new PlotAllocator(server, 0, TutorialConfig.MAX_PLOTS::get, TutorialConfig.WARM_PLOTS::get);
        current.registerMetrics();
        Tutorials.useSpaces(current);
    }

    static void shutdown() {
        if (current != null) {
            current.stop();
            current = null;
        }
        Tutorials.useSpaces(TutorialSpaces.NONE);
    }

    /** Publishes live plots and the queue length on the metrics endpoint. */
    public void registerMetrics() {
        ArfforniaMetrics.gauge("arffornia_tutorial_plots_live", () -> plots.stream().filter(p -> p.state == State.IN_USE).count());
        ArfforniaMetrics.gauge("arffornia_tutorial_queue_length", queue::size);
    }

    public void offlineHoldTicks(int value) {
        offlineHoldTicks = value;
    }

    ServerLevel level() {
        ServerLevel level = server.getLevel(TutorialDimension.LEVEL);
        if (level == null) {
            throw new IllegalStateException("the tutorial dimension " + TutorialDimension.LEVEL.location() + " is not loaded");
        }
        return level;
    }

    public List<Plot> plots() {
        return List.copyOf(plots);
    }

    public int queueLength() {
        return queue.size();
    }

    /** 1 for the head of the queue, 0 when the player is not waiting. */
    public int positionOf(UUID player) {
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).player.equals(player)) {
                return i + 1;
            }
        }
        return 0;
    }

    public static boolean isSanctioned(UUID player) {
        return SANCTIONED.contains(player);
    }

    // ------------------------------------------------------------------ TutorialSpaces

    @Override
    public Entry open(TutorialSession session, ServerPlayer owner) {
        ResourceLocation templateId = session.def().space().template();
        Optional<String> problem = templateProblem(templateId);
        if (problem.isPresent() || server.getLevel(TutorialDimension.LEVEL) == null) {
            String reason = problem.orElse("the tutorial dimension is not loaded");
            Arffornia.LOGGER.error("Tutorial {} cannot open a plot: {}", session.def().id(), reason);
            return new Entry.Refused(reason);
        }
        Plot plot = reservedFor(owner.getUUID(), templateId);
        if (plot == null && (queue.isEmpty() || queue.getFirst().player.equals(owner.getUUID()))) {
            plot = readyFor(templateId);
        }
        if (plot != null) {
            dequeue(owner.getUUID());
            enter(plot, session, owner);
            return new Entry.Entered(plot);
        }
        if (positionOf(owner.getUUID()) == 0) {
            Plot pasting = startPaste(templateId, owner.getUUID());
            queue.add(new Waiting(owner.getUUID(), session.def().id(), session.entry(), pasting != null));
            Arffornia.LOGGER.info("Tutorial {}: {} waits for a plot (position {}, {})", session.def().id(), owner.getName().getString(),
                    positionOf(owner.getUUID()), pasting != null ? "pasting plot " + pasting.index : "all plots busy");
        }
        int position = positionOf(owner.getUUID());
        Tutorials.hooks().forEach(h -> h.queued(owner, session.def(), position));
        return new Entry.Queued(position);
    }

    @Override
    public boolean join(TutorialSession session, ServerPlayer player) {
        Plot plot = plotOf(session);
        if (plot == null) {
            return false;
        }
        dequeue(player.getUUID());
        moveIn(plot, player);
        return true;
    }

    @Override
    public void exit(TutorialSession session, ServerPlayer player, boolean goHome) {
        if (goHome) {
            sendHome(player);
        } else {
            closeMenus(player);
            restore(player, false);
        }
        Plot plot = plotOf(session);
        List<ServerPlayer> staying = session.ended() ? List.of() : session.online(server).stream().filter(member -> member != player).toList();
        if (plot != null && !staying.isEmpty()) {
            server.getStructureManager().get(plot.template).ifPresent(template -> PlotMarkers.refill(plot.level(), plot.origin, template, session, staying));
        }
    }

    static void sendHome(ServerPlayer player) {
        closeMenus(player);
        restore(player, true);
        Progressions.sendCachedState(player);
    }

    @Override
    public void close(TutorialSession session, boolean membersOffline) {
        Plot plot = plotOf(session);
        if (plot == null) {
            return;
        }
        plot.session = null;
        forceChunks(plot, false);
        if (membersOffline) {
            plot.state = State.HELD;
            plot.heldFor = session.owner();
            plot.heldUntil = ticks + offlineHoldTicks;
        } else {
            reset(plot);
        }
    }

    /**
     * Pastes the session's plot again in this tick, takes back what the tour gave and brings every member to the
     * arrival point: a restart or a step back starts from the same factory as the first entry. The saved inventory
     * stays as it is.
     */
    @Override
    public boolean rebuild(TutorialSession session, List<ServerPlayer> members) {
        Plot plot = plotOf(session);
        if (plot == null || plot.state != State.IN_USE) {
            return false;
        }
        plot.state = State.PASTING;
        plot.nextLayer = -1;
        do {
            paste(plot);
        } while (plot.state != State.READY);
        plot.state = State.IN_USE;
        forceChunks(plot, true);
        PlotMarkers.linkMachines(level(), plot.origin, MAX_SIZE, session.sandboxId());
        for (ServerPlayer member : members) {
            closeMenus(member);
            member.getInventory().clearContent();
            member.inventoryMenu.broadcastChanges();
            teleport(member, level(), plot.spawn.getX() + 0.5, plot.spawn.getY(), plot.spawn.getZ() + 0.5,
                    Float.isNaN(plot.spawnYaw) ? member.getYRot() : plot.spawnYaw, Float.isNaN(plot.spawnYaw) ? member.getXRot() : 10f);
        }
        Arffornia.LOGGER.info("Tutorial {}: plot {} rebuilt for {} member(s)", session.def().id(), plot.index, members.size());
        return true;
    }

    @Override
    public boolean allowsTips(ServerPlayer player) {
        return !TutorialDimension.isIn(player);
    }

    /** {@code /tutorial admin plots free}: its members go home with their inventory, then the plot is reset. */
    public boolean free(int index) {
        if (index < 0 || index >= plots.size()) {
            return false;
        }
        Plot plot = plots.get(index);
        TutorialSession session = plot.session;
        if (session != null) {
            for (ServerPlayer member : session.online(server)) {
                Tutorials.leave(member, TutorialHooks.LeaveReason.LEAVE);
            }
        }
        if (plot.state != State.FREE && plot.state != State.PASTING && plot.state != State.RESETTING) {
            plot.session = null;
            plot.heldFor = null;
            forceChunks(plot, false);
            reset(plot);
        }
        return true;
    }

    // ------------------------------------------------------------------ the queue

    /** {@code Go now}: the head of the queue takes the plot offered to them. */
    @Override
    public boolean accept(ServerPlayer player) {
        Waiting waiting = waiting(player.getUUID());
        if (waiting == null || reservedFor(player.getUUID(), null) == null) {
            return false;
        }
        Tutorials.Begin begin = Tutorials.begin(player, waiting.tutorial, waiting.entry);
        return begin.outcome() == Tutorials.Outcome.STARTED || begin.outcome() == Tutorials.Outcome.RESUMED;
    }

    /** {@code Later}, a disconnect or {@code /tutorial leave}: out of the queue, and the plot offered goes to the next. */
    public boolean leaveQueue(UUID player) {
        boolean waited = dequeue(player);
        for (Plot plot : plots) {
            if (player.equals(plot.reservedFor) && plot.state == State.READY) {
                plot.reservedFor = null;
                plot.offerUntil = -1;
            }
        }
        return waited;
    }

    private boolean dequeue(UUID player) {
        return queue.removeIf(w -> w.player.equals(player));
    }

    @Nullable
    private Waiting waiting(UUID player) {
        return queue.stream().filter(w -> w.player.equals(player)).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ ticking

    public void tick() {
        ticks++;
        for (Plot plot : plots) {
            switch (plot.state) {
                case PASTING, RESETTING -> paste(plot);
                case READY -> {
                    // They left the queue, or got another room, while this one was being pasted.
                    if (plot.reservedFor != null && waiting(plot.reservedFor) == null) {
                        plot.reservedFor = null;
                        plot.offerUntil = -1;
                    }
                    if (plot.offerUntil >= 0 && ticks > plot.offerUntil && plot.reservedFor != null) {
                        UUID late = plot.reservedFor;
                        Waiting waiting = waiting(late);
                        leaveQueue(late);
                        ServerPlayer player = server.getPlayerList().getPlayer(late);
                        if (player != null && waiting != null) {
                            TutorialRegistry.get(waiting.tutorial).ifPresent(def -> Tutorials.hooks().forEach(h -> h.queued(player, def, 0)));
                        }
                    }
                }
                case HELD -> {
                    if (ticks > plot.heldUntil) {
                        plot.heldFor = null;
                        reset(plot);
                    }
                }
                default -> {
                }
            }
        }
        serveQueue();
        warm();
        if (ticks % WAY_HOME_TICKS == 0) {
            plots.forEach(this::loadWayHome);
        }
        if (ticks % ISOLATION_TICKS == 0 && server.getLevel(TutorialDimension.LEVEL) != null) {
            isolate();
        }
    }

    /**
     * Loads the place each member goes back to while they play the last step. It was unloaded during the tour, and the
     * teleport home would load it within one tick: that froze the beta server for 2.9 s.
     */
    private void loadWayHome(Plot plot) {
        TutorialSession session = plot.session;
        if (session == null || session.ended() || session.stepIndex() < session.def().steps().size() - 1) {
            return;
        }
        for (ServerPlayer member : session.online(server)) {
            member.getData(ModAttachments.TUTORIALS).savedInventory().ifPresent(saved -> {
                ServerLevel home = server.getLevel(saved.dimension());
                if (home != null && !TutorialDimension.is(home)) {
                    ChunkPos chunk = new ChunkPos(BlockPos.containing(saved.x(), saved.y(), saved.z()));
                    home.getChunkSource().addRegionTicket(WAY_HOME, chunk, WAY_HOME_RADIUS, chunk);
                }
            });
        }
    }

    private void serveQueue() {
        for (Waiting waiting : List.copyOf(queue)) {
            ServerPlayer player = server.getPlayerList().getPlayer(waiting.player);
            if (player == null) {
                leaveQueue(waiting.player);
                continue;
            }
            Optional<TutorialDef> def = TutorialRegistry.get(waiting.tutorial);
            if (def.isEmpty() || !def.get().space().isInstanced()) {
                leaveQueue(waiting.player);
                continue;
            }
            ResourceLocation templateId = def.get().space().template();
            Plot plot = reservedFor(waiting.player, templateId);
            if (plot == null) {
                plot = readyFor(templateId);
                if (plot == null) {
                    if (pastingFor(waiting.player) == null && startPaste(templateId, waiting.player) == null) {
                        break;
                    }
                    continue;
                }
                plot.reservedFor = waiting.player;
            }
            if (plot.state != State.READY || plot.offerUntil >= 0) {
                continue;
            }
            if (waiting.direct) {
                Tutorials.begin(player, waiting.tutorial, waiting.entry);
            } else {
                plot.offerUntil = ticks + OFFER_TICKS;
                Tutorials.hooks().forEach(h -> h.roomReady(player, def.get(), OFFER_TICKS / 20));
            }
        }
    }

    private void warm() {
        if (!queue.isEmpty()) {
            return;
        }
        Optional<TutorialDef> def = TutorialRegistry.get(WARM_TUTORIAL).filter(d -> d.space().isInstanced());
        if (def.isEmpty() || templateProblem(def.get().space().template()).isPresent() || server.getLevel(TutorialDimension.LEVEL) == null) {
            return;
        }
        ResourceLocation templateId = def.get().space().template();
        long warm = plots.stream().filter(p -> p.reservedFor == null && templateId.equals(p.template)
                && (p.state == State.READY || p.state == State.PASTING || p.state == State.RESETTING)).count();
        if (warm < warmPlots.getAsInt()) {
            startPaste(templateId, null);
        }
    }

    // ------------------------------------------------------------------ plots

    @Nullable
    public Plot plotOf(TutorialSession session) {
        for (Plot plot : plots) {
            if (plot.session == session) {
                return plot;
            }
        }
        return null;
    }

    /** A plot held for this player after a disconnect, or prepared or offered for them; any template when null. */
    @Nullable
    private Plot reservedFor(UUID player, @Nullable ResourceLocation templateId) {
        for (Plot plot : plots) {
            boolean template = templateId == null || templateId.equals(plot.template);
            if (template && plot.state == State.HELD && player.equals(plot.heldFor)) {
                return plot;
            }
            if (template && plot.state == State.READY && player.equals(plot.reservedFor)) {
                return plot;
            }
        }
        return null;
    }

    @Nullable
    private Plot pastingFor(UUID player) {
        for (Plot plot : plots) {
            if (player.equals(plot.reservedFor) && (plot.state == State.PASTING || plot.state == State.RESETTING)) {
                return plot;
            }
        }
        return null;
    }

    @Nullable
    private Plot readyFor(ResourceLocation templateId) {
        for (Plot plot : plots) {
            if (plot.state == State.READY && plot.reservedFor == null && templateId.equals(plot.template)) {
                return plot;
            }
        }
        return null;
    }

    /** Starts pasting a template on a free plot, a new one within the budget, or a ready one of another template. */
    @Nullable
    private Plot startPaste(ResourceLocation templateId, @Nullable UUID reservedFor) {
        Plot plot = null;
        for (Plot candidate : plots) {
            if (candidate.state == State.FREE) {
                plot = candidate;
                break;
            }
        }
        if (plot == null && plots.size() < maxPlots.getAsInt()) {
            plot = new Plot(plots.size());
            plots.add(plot);
        }
        if (plot == null) {
            for (Plot candidate : plots) {
                if (candidate.state == State.READY && candidate.reservedFor == null && !templateId.equals(candidate.template)) {
                    plot = candidate;
                    break;
                }
            }
        }
        if (plot == null) {
            return null;
        }
        plot.template = templateId;
        plot.reservedFor = reservedFor;
        plot.offerUntil = -1;
        plot.state = State.PASTING;
        plot.nextLayer = -1;
        return plot;
    }

    private void reset(Plot plot) {
        plot.state = State.RESETTING;
        plot.reservedFor = null;
        plot.offerUntil = -1;
        plot.nextLayer = -1;
    }

    /** Clears the plot's box a few layers per tick, from the top, then places the template. */
    private void paste(Plot plot) {
        ServerLevel level = level();
        int bottom = plot.origin.getY() - MARGIN;
        int top = plot.origin.getY() + MAX_SIZE.getY() + 2 * MARGIN - 1;
        if (plot.nextLayer < 0) {
            forceChunks(plot, true);
            for (Entity entity : level.getEntities((Entity) null, plot.bounds(), e -> !(e instanceof Player))) {
                entity.discard();
            }
            plot.nextLayer = top;
        }
        int minX = plot.origin.getX() - MARGIN;
        int minZ = plot.origin.getZ() - MARGIN;
        int maxX = plot.origin.getX() + MAX_SIZE.getX() + MARGIN - 1;
        int maxZ = plot.origin.getZ() + MAX_SIZE.getZ() + MARGIN - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int layer = 0; layer < LAYERS_PER_TICK && plot.nextLayer >= bottom; layer++, plot.nextLayer--) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, plot.nextLayer, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), CLEAR_FLAGS);
                    }
                }
            }
        }
        if (plot.nextLayer >= bottom) {
            return;
        }
        for (Entity entity : level.getEntities((Entity) null, plot.bounds(), e -> !(e instanceof Player))) {
            entity.discard();
        }
        StructureTemplate template = server.getStructureManager().get(plot.template).orElseThrow();
        template.placeInWorld(level, plot.origin, plot.origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        plot.size = template.getSize();
        plot.spawn = spawnOf(level, plot);
        plot.spawnYaw = Float.NaN;
        plot.groups = Map.of();
        plot.tower = PlotMarkers.tower(template, plot.origin);
        PlotMarkers.apply(level, plot.origin, template, (spawnPos, yaw) -> {
            plot.spawn = spawnPos;
            plot.spawnYaw = yaw;
        }, groups -> plot.groups = groups);
        plot.state = State.READY;
        plot.nextLayer = -1;
        forceChunks(plot, false);
    }

    /** The top of the template's middle column, so the arrival is on the factory, not in the void. */
    private static BlockPos spawnOf(ServerLevel level, Plot plot) {
        int x = plot.size.getX() / 2;
        int z = plot.size.getZ() / 2;
        for (int y = plot.size.getY() - 1; y >= 0; y--) {
            BlockPos pos = plot.origin.offset(x, y, z);
            if (!level.getBlockState(pos).isAir()) {
                return pos.above();
            }
        }
        return plot.origin.offset(x, 1, z);
    }

    private void forceChunks(Plot plot, boolean force) {
        ServerLevel level = level();
        int minX = (plot.origin.getX() - MARGIN) >> 4;
        int maxX = (plot.origin.getX() + MAX_SIZE.getX() + MARGIN) >> 4;
        int minZ = (plot.origin.getZ() - MARGIN) >> 4;
        int maxZ = (plot.origin.getZ() + MAX_SIZE.getZ() + MARGIN) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                level.setChunkForced(x, z, force);
            }
        }
    }

    private Optional<String> templateProblem(@Nullable ResourceLocation templateId) {
        if (templateId == null) {
            return Optional.of("no template");
        }
        Optional<StructureTemplate> template = server.getStructureManager().get(templateId);
        if (template.isEmpty()) {
            return Optional.of("missing template " + templateId);
        }
        Vec3i size = template.get().getSize();
        if (size.getX() > MAX_SIZE.getX() || size.getY() > MAX_SIZE.getY() || size.getZ() > MAX_SIZE.getZ()) {
            return Optional.of("template " + templateId + " is " + size.toShortString() + ", more than " + MAX_SIZE.toShortString());
        }
        return Optional.empty();
    }

    /** Releases the chunks the plots hold; the plots themselves are re-pasted after a restart. */
    public void stop() {
        if (server.getLevel(TutorialDimension.LEVEL) == null) {
            return;
        }
        for (Plot plot : plots) {
            if (plot.state != State.FREE) {
                forceChunks(plot, false);
            }
        }
    }

    // ------------------------------------------------------------------ entering and leaving

    private void enter(Plot plot, TutorialSession session, ServerPlayer owner) {
        boolean used = plot.state == State.HELD;
        plot.state = State.IN_USE;
        plot.session = session;
        plot.reservedFor = null;
        plot.offerUntil = -1;
        plot.heldFor = null;
        forceChunks(plot, true);
        PlotMarkers.linkMachines(level(), plot.origin, MAX_SIZE, session.sandboxId());
        moveIn(plot, owner);
        if (used) {
            rebuild(session, List.of(owner));
        }
    }

    /** The save is written before the swap, and never over an older save that was not given back yet. */
    private void moveIn(Plot plot, ServerPlayer player) {
        swapInventory(player, "plot " + plot.index);
        teleport(player, level(), plot.spawn.getX() + 0.5, plot.spawn.getY(), plot.spawn.getZ() + 0.5,
                Float.isNaN(plot.spawnYaw) ? player.getYRot() : plot.spawnYaw, Float.isNaN(plot.spawnYaw) ? player.getXRot() : 10f);
    }

    static void swapInventory(ServerPlayer player, String destination) {
        closeMenus(player);
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        if (state.savedInventory().filter(SavedInventory::hasItems).isEmpty()) {
            SavedInventory saved = SavedInventory.capture(player);
            player.setData(ModAttachments.TUTORIALS, state.withSaved(Optional.of(saved)));
            Arffornia.LOGGER.info("Tutorial: saved {} item stacks and {} XP levels of {} before {}", saved.itemStacks(), player.experienceLevel,
                    player.getName().getString(), destination);
        }
        SavedInventory.strip(player);
        player.inventoryMenu.broadcastChanges();
    }

    /**
     * Empties the 2x2 grid into the inventory before a swap. {@code closeContainer} only empties the menu on top, and
     * the grid keeps its items behind any other menu: a vanilla client sends no close for the inventory screen.
     */
    private static void closeMenus(ServerPlayer player) {
        player.closeContainer();
        player.inventoryMenu.removed(player);
    }

    /**
     * Gives a player their saved inventory back, whenever one is saved. {@code goHome} also moves them to where they
     * were and forgets the save; otherwise the way home is kept for the next login. A dead player's inventory does not
     * pass to their respawn: the save waits for it.
     */
    public static void restore(ServerPlayer player, boolean goHome) {
        if (player.isDeadOrDying()) {
            return;
        }
        TutorialState state = player.getData(ModAttachments.TUTORIALS);
        Optional<SavedInventory> saved = state.savedInventory();
        if (saved.isEmpty()) {
            if (goHome && TutorialDimension.isIn(player)) {
                sendToSpawn(player);
            }
            return;
        }
        int stacks = saved.get().itemStacks();
        SavedInventory rest = saved.get().giveBack(player);
        if (stacks > 0) {
            Arffornia.LOGGER.info("Tutorial: gave {} item stacks back to {}", stacks, player.getName().getString());
        }
        if (!goHome) {
            player.setData(ModAttachments.TUTORIALS, state.withSaved(Optional.of(rest)));
            return;
        }
        player.setData(ModAttachments.TUTORIALS, state.withSaved(Optional.empty()));
        ServerLevel home = player.server.getLevel(rest.dimension());
        if (home == null || TutorialDimension.is(home)) {
            sendToSpawn(player);
        } else {
            teleport(player, home, rest.x(), rest.y(), rest.z(), rest.yaw(), rest.pitch());
            GateCountdowns.placed(player);
        }
        // Told on the way home and not when the items are given back: after a disconnect that is the next login.
        LootStash.tellWhatNeedsRoom(player);
    }

    private static void sendToSpawn(ServerPlayer player) {
        ServerLevel overworld = player.server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        teleport(player, overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
    }

    static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        SANCTIONED.add(player.getUUID());
        try {
            player.teleportTo(level, x, y, z, yaw, pitch);
            if (player.level() == level) {
                // A fake player's connection ignores teleports.
                player.moveTo(x, y, z, yaw, pitch);
            }
            player.resetFallDistance();
        } finally {
            SANCTIONED.remove(player.getUUID());
        }
    }

    // ------------------------------------------------------------------ isolation

    /** Players outside their plot are moved back; players without a plot are sent out. Operators in creative stay. */
    private void isolate() {
        for (ServerPlayer player : List.copyOf(level().players())) {
            if (player.isDeadOrDying() || player.hasPermissions(2) && (player.isCreative() || player.isSpectator())) {
                continue;
            }
            Plot plot = Tutorials.sessionOf(player.getUUID()).map(this::plotOf).orElse(null);
            if (plot == null) {
                if (isOwnPlotGrid(player)) {
                    Arffornia.LOGGER.warn("Tutorial: {} was in the tutorial dimension without a plot, sent out", player.getName().getString());
                    restore(player, true);
                }
            } else if (!plot.bounds().contains(player.position())) {
                teleport(player, level(), plot.spawn.getX() + 0.5, plot.spawn.getY(), plot.spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
            }
        }
    }

    /** Each allocator watches its own row, so a test allocator never moves the players of another one. */
    private boolean isOwnPlotGrid(ServerPlayer player) {
        int playerRow = Math.floorDiv((int) Math.floor(player.getZ()) + SPACING / 2, SPACING);
        return playerRow == row;
    }
}
