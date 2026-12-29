package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A tutorial being played: by one player in the world, or by a party in a plot (spec 023 Concurrency). A step
 * completes for the whole party when any member does it. Lives on the server thread only.
 */
public final class TutorialSession {
    private final TutorialDef def;
    private final UUID owner;
    private final String entry;
    /** Members in join order; the reference is kept for fake players, which the player list does not know. */
    private final Map<UUID, ServerPlayer> members = new LinkedHashMap<>();
    private int stepIndex;
    private long stepStartedTick;
    private long stepStartedAt;
    private final long startedAt;
    @Nullable
    private TutorialSpaces.Plot plot;
    private boolean ended;
    /** The sandbox progression (D2): what the party targeted and delivered, never sent to the website. */
    @Nullable
    private String sandboxTarget;
    private final java.util.Set<String> sandboxDelivered = new java.util.LinkedHashSet<>();
    private final long sandboxId = TutorialSandbox.nextId();

    TutorialSession(TutorialDef def, ServerPlayer owner, String entry, long now) {
        this.def = def;
        this.owner = owner.getUUID();
        this.entry = entry;
        this.startedAt = now;
        members.put(owner.getUUID(), owner);
    }

    public TutorialDef def() {
        return def;
    }

    public UUID owner() {
        return owner;
    }

    public String entry() {
        return entry;
    }

    public int stepIndex() {
        return stepIndex;
    }

    public TutorialStep step() {
        return def.steps().get(stepIndex);
    }

    public long stepStartedTick() {
        return stepStartedTick;
    }

    public long stepStartedAt() {
        return stepStartedAt;
    }

    public long startedAt() {
        return startedAt;
    }

    public boolean ended() {
        return ended;
    }

    void end() {
        ended = true;
    }

    void moveTo(int index, long tick, long now) {
        stepIndex = index;
        stepStartedTick = tick;
        stepStartedAt = now;
    }

    @Nullable
    public TutorialSpaces.Plot plot() {
        return plot;
    }

    void plot(@Nullable TutorialSpaces.Plot plot) {
        this.plot = plot;
    }

    /** The plot origin that relative positions start from; null in the real world. */
    @Nullable
    public BlockPos origin() {
        return plot == null ? null : plot.origin();
    }

    @Nullable
    public String sandboxTarget() {
        return sandboxTarget;
    }

    void sandboxTarget(@Nullable String milestoneKey) {
        sandboxTarget = milestoneKey;
    }

    /** The id machines placed in this session's plot are linked to; never a website progression. */
    public long sandboxId() {
        return sandboxId;
    }

    public java.util.Set<String> sandboxDelivered() {
        return java.util.Collections.unmodifiableSet(sandboxDelivered);
    }

    /** The engine tick of the last plot rebuild, so a held button cannot paste the plot every few ticks. */
    long rebuiltAt = Long.MIN_VALUE / 2;

    /** The block highlight each member sees ({@link TutorialRoute}); empty for a step that points at no block. */
    final java.util.Map<java.util.UUID, com.google.gson.JsonObject> routeShown = new java.util.HashMap<>();

    /** What the current step left for its members to take. */
    final PlotStock stock = new PlotStock();

    /** Whose own act completes a step right now: a rocket that leaves for it is theirs to watch. */
    @Nullable
    ServerPlayer launcher;

    /** A rebuilt plot starts again with nothing targeted or delivered. */
    void resetSandbox() {
        sandboxTarget = null;
        sandboxDelivered.clear();
    }

    /** False when the milestone was already delivered in this session. */
    boolean sandboxDeliver(String milestoneKey) {
        return sandboxDelivered.add(milestoneKey);
    }

    public List<UUID> memberIds() {
        return List.copyOf(members.keySet());
    }

    /**
     * Who may rebuild the party's plot: the player who started the tour, or while they are away the member who joined
     * first among those online.
     */
    public Optional<ServerPlayer> leader(MinecraftServer server) {
        List<ServerPlayer> online = online(server);
        return online.stream().filter(member -> member.getUUID().equals(owner)).findFirst().or(() -> online.stream().findFirst());
    }

    public boolean isLeader(ServerPlayer player) {
        return leader(player.server).map(leader -> leader.getUUID().equals(player.getUUID())).orElse(false);
    }

    public boolean isMember(UUID player) {
        return members.containsKey(player);
    }

    public int partySize() {
        return members.size();
    }

    void add(ServerPlayer player) {
        members.put(player.getUUID(), player);
    }

    void remove(UUID player) {
        members.remove(player);
    }

    /** Online members, as the current entities (a respawn replaces a player's entity). */
    public List<ServerPlayer> online(MinecraftServer server) {
        List<ServerPlayer> online = new ArrayList<>();
        for (Map.Entry<UUID, ServerPlayer> member : members.entrySet()) {
            ServerPlayer current = server.getPlayerList().getPlayer(member.getKey());
            if (current != null) {
                online.add(current);
            } else if (!member.getValue().isRemoved()) {
                online.add(member.getValue());
            }
        }
        return online;
    }
}
