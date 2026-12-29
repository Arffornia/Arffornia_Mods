package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.config.ClientConfig;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import fr.thegostsniperfr.arffornia.client.scene.SceneRun;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.keys.BeginnerKeys;
import fr.thegostsniperfr.arffornia.client.keys.BeginnerKeysScreen;
import fr.thegostsniperfr.arffornia.client.multiblock.MultiblockHologram;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.client.help.HelpScreen;
import fr.thegostsniperfr.arffornia.client.help.PathScreen;
import fr.thegostsniperfr.arffornia.client.rocket.RocketClient;
import fr.thegostsniperfr.arffornia.help.NextStep;
import fr.thegostsniperfr.arffornia.network.ClientboundAfterTourPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundNextStepsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialReportPacket;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket;
import fr.thegostsniperfr.arffornia.tutorial.TutorialClientHooks;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * What the client knows of the player's tutorials (spec 023 work item 5): the tracker, what the current step
 * highlights, the chip, the queue, and the cards waiting for a free moment to open. Client thread only.
 */
public final class TutorialClient implements TutorialClientHooks.Sink {
    public static final TutorialClient INSTANCE = new TutorialClient();

    public enum Kind { BLOCK, SLOT, WIDGET }

    /** A highlight of the current step; {@code box} is in world coordinates; {@code trail} leads the player to a block,
     * by way of {@code stand} when the step names where to stand to reach it. */
    public record Highlight(Kind kind, @Nullable AABB box, int slot, String widget, @Nullable String milestone, boolean trail, @Nullable BlockPos stand) {
    }

    private static final double PLACE_REACHED = 6;

    private static final Map<String, BiConsumer<JsonObject, Optional<BlockPos>>> EXTRA_ACTIONS = new HashMap<>();

    @Nullable
    private ClientboundTutorialStepPacket step;
    private long stepAt;
    private static final long NEVER = Long.MIN_VALUE / 2;
    private long pointedAt = NEVER;
    /** Set by STEP_DONE: the next step packet starts a step, even the same one (a restart on it), not a refresh of the leader. */
    private boolean stepClosed;
    private ItemStack hudIcon = ItemStack.EMPTY;
    @Nullable
    private Component hudText;
    private String hudProgress = "";
    private final List<Highlight> highlights = new ArrayList<>();
    @Nullable
    private String askedGoal;
    @Nullable
    private Highlight place;
    @Nullable
    private ResourceKey<Level> placeIn;
    /** What to do at the highlighted block, in place of the step's hint; null when the highlight says nothing. */
    @Nullable
    private Component routeHint;
    @Nullable
    private String viewerCard;
    private long chipUntil;
    private int queuePosition;
    private int queueMinutes;
    private boolean welcomePending;
    private boolean keysChecked;
    private final Deque<Screen> pendingCards = new ArrayDeque<>();

    private TutorialClient() {
    }

    /**
     * For client actions drawn elsewhere ({@code power_on} by the plot, {@code scene} by the scene library): the
     * handler gets the arguments and the plot origin.
     */
    public static void registerAction(String type, BiConsumer<JsonObject, Optional<BlockPos>> handler) {
        EXTRA_ACTIONS.put(type, handler);
    }

    // ------------------------------------------------------------------ state for the HUD and screens

    @Nullable
    public ClientboundTutorialStepPacket step() {
        return step;
    }

    public long stepAgeMs() {
        return Util.getMillis() - stepAt;
    }

    /** Draws the eye to the step's panel, which stays where it is; the player's view does not move. */
    public void pointAtStep() {
        pointedAt = Util.getMillis();
    }

    /** The film hid the step it played over: the step starts for the player now. */
    void filmEnded() {
        stepAt = Util.getMillis();
    }

    long pointedMs() {
        return Util.getMillis() - pointedAt;
    }

    public ItemStack icon() {
        return hudIcon.isEmpty() && step != null ? step.icon() : hudIcon;
    }

    public Component objective() {
        return KeyText.expand(hudText != null ? hudText : step == null ? Component.empty() : step.objective());
    }

    public Optional<Component> hint() {
        return rawHint().map(KeyText::expand);
    }

    /** What the open screen says about its outlined part, else what to do at the highlighted block, else the step's hint. */
    private Optional<Component> rawHint() {
        if (step == null) {
            return Optional.empty();
        }
        Component onScreen = TutorialHighlights.screenHint(Minecraft.getInstance().screen);
        if (onScreen != null) {
            return Optional.of(onScreen);
        }
        return routeHint != null ? Optional.of(routeHint) : step.hint();
    }

    /** The items the objective and hint name, but the tracker's own icon: drawn as icon chips under the text. */
    public List<ItemStack> namedItems() {
        List<ItemStack> items = new ArrayList<>();
        if (step == null) {
            return items;
        }
        List<ItemStack> named = new ArrayList<>(KeyText.items(hudText != null ? hudText : step.objective()));
        rawHint().ifPresent(hint -> named.addAll(KeyText.items(hint)));
        ItemStack icon = icon();
        for (ItemStack stack : named) {
            if (!(!icon.isEmpty() && stack.is(icon.getItem())) && items.stream().noneMatch(known -> known.is(stack.getItem()))) {
                items.add(stack);
            }
        }
        return items;
    }

    public String progress() {
        return hudProgress;
    }

    public List<Highlight> highlights() {
        return highlights.isEmpty() && place != null ? List.of(place) : highlights;
    }

    /** Points at a goal the player asked for on the goals page they just opened; empty points at none. */
    public void showGoal(String milestone) {
        askedGoal = milestone.isEmpty() ? null : milestone;
    }

    /** Leads the player to a block they asked for, until they are there; a step's own targets come first. */
    public void leadTo(BlockPos pos) {
        place = new Highlight(Kind.BLOCK, new AABB(pos), -1, "", null, true, null);
        placeIn = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.dimension();
    }

    @Nullable
    public String viewerCard() {
        return viewerCard != null ? viewerCard : askedGoal;
    }

    public boolean chipVisible() {
        return Util.getMillis() < chipUntil && (step == null || !step.visible());
    }

    public int queuePosition() {
        return queuePosition;
    }

    public int queueMinutes() {
        return queueMinutes;
    }

    public boolean waitsOn(String trigger) {
        return step != null && step.visible() && step.waitsOn().equals(trigger);
    }

    // ------------------------------------------------------------------ packets

    @Override
    public void step(ClientboundTutorialStepPacket packet) {
        if (!packet.visible()) {
            clear();
            TutorialCamera.stop(false);
            step = null;
            return;
        }
        boolean newStep = step == null || !step.tutorial().equals(packet.tutorial()) || step.step() != packet.step();
        boolean entered = newStep || stepClosed;
        stepClosed = false;
        step = packet;
        if (newStep) {
            stepAt = Util.getMillis();
        }
        if (entered && packet.waitsOn().equals("confirm")) {
            // The card covers the tracker, so it says the hint too.
            Component said = packet.hint().<Component>map(hint -> KeyText.expand(packet.objective()).copy().append(". ").append(KeyText.expand(hint))).orElse(packet.objective());
            offer(new TutorialCardScreen(TutorialCardScreen.Kind.CONFIRM, packet.tutorial(), said, 0, 0));
        }
    }

    private void clear() {
        highlights.clear();
        routeHint = null;
        if (viewerCard != null) {
            viewerCard = null;
            WebProgression.highlight(null);
        }
        hudIcon = ItemStack.EMPTY;
        hudText = null;
        hudProgress = "";
        MultiblockHologram.pin(null);
    }

    @Override
    public void action(ClientboundTutorialActionPacket packet) {
        JsonObject args;
        try {
            JsonElement parsed = JsonParser.parseString(packet.args());
            args = parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException e) {
            Arffornia.LOGGER.warn("Tutorial action {} with unreadable arguments", packet.action());
            return;
        }
        Optional<BlockPos> origin = packet.origin();
        switch (packet.action()) {
            case ClientboundTutorialActionPacket.STEP_DONE -> {
                clear();
                stepClosed = true;
            }
            case ClientboundTutorialActionPacket.CINEMATIC_BODY -> {
                try {
                    CinematicBodies.hide(java.util.UUID.fromString(args.get("player").getAsString()), args.get("seconds").getAsFloat());
                } catch (RuntimeException e) {
                    Arffornia.LOGGER.warn("Tutorial cinematic body notice with unreadable arguments");
                }
            }
            case ClientboundTutorialActionPacket.WATCH_LAUNCH -> RocketClient.watchNextLaunch();
            case "toast" -> Minecraft.getInstance().getToasts().addToast(new TipToast(item(args, "icon"), KeyText.expand(TutorialTexts.text(args.get("text"))),
                    args.has("known") ? args.get("known").getAsString() : ""));
            case "hud" -> {
                if (args.has("icon")) {
                    hudIcon = item(args, "icon");
                }
                if (args.has("text")) {
                    hudText = TutorialTexts.text(args.get("text"));
                }
                if (args.has("progress")) {
                    hudProgress = args.get("progress").getAsString();
                }
            }
            case "highlight" -> {
                if (args.has("replace")) {
                    highlights.removeIf(shown -> shown.kind() == Kind.BLOCK);
                    routeHint = args.has("text") ? TutorialTexts.text(args.get("text")) : null;
                }
                highlight(args.getAsJsonObject("target"), origin);
            }
            case "hologram" -> {
                if (args.has("pos")) {
                    MultiblockHologram.pin(at(args.getAsJsonArray("pos"), origin));
                }
            }
            case "camera_path" -> {
                List<Vec3> points = new ArrayList<>();
                for (JsonElement point : args.getAsJsonArray("points")) {
                    points.add(Vec3.atCenterOf(at(point.getAsJsonArray(), origin)));
                }
                Vec3 lookAt = args.has("look_at") ? Vec3.atCenterOf(at(args.getAsJsonArray("look_at"), origin)) : null;
                TutorialCamera.start(points, lookAt, args.has("seconds") ? args.get("seconds").getAsFloat() : 8f);
            }
            case "camera_tour" -> {
                List<TutorialCamera.Shot> shots = new ArrayList<>();
                for (JsonElement element : args.getAsJsonArray("shots")) {
                    JsonObject shot = element.getAsJsonObject();
                    List<Vec3> points = new ArrayList<>();
                    for (JsonElement point : shot.getAsJsonArray("points")) {
                        points.add(Vec3.atCenterOf(at(point.getAsJsonArray(), origin)));
                    }
                    Vec3 lookAt = shot.has("look_at") ? Vec3.atCenterOf(at(shot.getAsJsonArray("look_at"), origin)) : null;
                    Component caption = shot.has("caption") ? TutorialTexts.text(shot.get("caption")) : Component.empty();
                    shots.add(new TutorialCamera.Shot(points, lookAt, shot.get("seconds").getAsFloat(), caption,
                            shot.has("target") ? box(shot.getAsJsonObject("target"), origin) : null));
                }
                TutorialCamera.play(shots);
            }
            default -> {
                BiConsumer<JsonObject, Optional<BlockPos>> handler = EXTRA_ACTIONS.get(packet.action());
                if (handler != null) {
                    handler.accept(args, origin);
                } else {
                    Arffornia.LOGGER.debug("Tutorial client action {} has no handler on this client", packet.action());
                }
            }
        }
    }

    private void highlight(JsonObject target, Optional<BlockPos> origin) {
        boolean trail = !target.has("trail") || target.get("trail").getAsBoolean();
        BlockPos stand = origin.isPresent() && target.has("stand") ? at(target.getAsJsonArray("stand"), origin) : null;
        if (target.has("viewer_card")) {
            viewerCard = target.get("viewer_card").getAsString();
            WebProgression.highlight(viewerCard);
        } else if (target.has("slot")) {
            highlights.add(new Highlight(Kind.SLOT, null, target.get("slot").getAsInt(), "", null, false, null));
        } else if (target.has("widget")) {
            highlights.add(new Highlight(Kind.WIDGET, null, -1, target.get("widget").getAsString(),
                    target.has("milestone") ? target.get("milestone").getAsString() : null, false, null));
        } else if (origin.isPresent() && target.has("block")) {
            highlights.add(new Highlight(Kind.BLOCK, new AABB(at(target.getAsJsonArray("block"), origin)), -1, "", null, trail, stand));
        } else if (origin.isPresent() && target.has("area")) {
            JsonArray area = target.getAsJsonArray("area");
            BlockPos from = at(area.get(0).getAsJsonArray(), origin);
            BlockPos to = at(area.get(1).getAsJsonArray(), origin);
            highlights.add(new Highlight(Kind.BLOCK, AABB.encapsulatingFullBlocks(from, to), -1, "", null, trail, stand));
        }
    }

    /** The whole blocks from one corner to the other. */
    private static AABB box(JsonObject target, Optional<BlockPos> origin) {
        return AABB.encapsulatingFullBlocks(at(target.getAsJsonArray("from"), origin), at(target.getAsJsonArray("to"), origin));
    }

    private static BlockPos at(JsonArray pos, Optional<BlockPos> origin) {
        BlockPos relative = new BlockPos(pos.get(0).getAsInt(), pos.get(1).getAsInt(), pos.get(2).getAsInt());
        return origin.map(o -> o.offset(relative)).orElse(relative);
    }

    private static ItemStack item(JsonObject args, String key) {
        ResourceLocation id = args.has(key) ? ResourceLocation.tryParse(args.get(key).getAsString()) : null;
        return id != null && BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
    }

    @Override
    public void card(ClientboundTutorialCardPacket packet) {
        switch (packet.card()) {
            case WELCOME -> welcomePending = true;
            case CHIP -> chipUntil = packet.number() <= 0 ? 0 : Util.getMillis() + packet.number() * 1000L;
            case QUEUED -> {
                queuePosition = packet.number();
                queueMinutes = packet.seconds();
                if (packet.number() == 0 && Minecraft.getInstance().screen instanceof TutorialCardScreen card && card.kind() == TutorialCardScreen.Kind.ROOM_READY) {
                    card.onClose();
                }
            }
            case OPEN_RULES -> offer(new TutorialMenuScreen(null, "rules"));
            case ROOM_READY -> {
                queuePosition = 0;
                offer(new TutorialCardScreen(TutorialCardScreen.Kind.ROOM_READY, packet.tutorial(), packet.title(), 0, packet.seconds()));
            }
            case RESUME -> offer(new TutorialCardScreen(TutorialCardScreen.Kind.RESUME, packet.tutorial(), packet.title(), packet.number(), 0));
            case FRIEND_REQUEST -> {
                pendingCards.removeIf(waiting -> waiting instanceof TutorialCardScreen card && card.isRequestFrom(packet.tutorial()));
                offer(new TutorialCardScreen(TutorialCardScreen.Kind.FRIEND_REQUEST, packet.tutorial(), packet.title(), 0, packet.seconds()));
            }
            case TELEPORT -> offer(new TutorialCardScreen(TutorialCardScreen.Kind.TELEPORT, packet.tutorial(), packet.title(), 0, packet.seconds()));
            case NOTICE -> Minecraft.getInstance().getToasts().addToast(new TipToast(ItemStack.EMPTY, packet.title(), true));
        }
    }

    @Override
    public void menu(ClientboundTutorialMenuPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TutorialMenuScreen menu) {
            menu.update(packet);
        } else {
            mc.setScreen(new TutorialMenuScreen(packet, packet.tab()));
        }
    }

    @Override
    public void paths(ClientboundPathsPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PathScreen open) {
            open.update(packet);
        } else {
            offer(new PathScreen(packet));
        }
    }

    @Override
    public void nextSteps(ClientboundNextStepsPacket packet) {
        if (Minecraft.getInstance().screen instanceof HelpScreen help) {
            help.update(packet.steps(), packet.goals());
        }
    }

    @Override
    public void afterTour(ClientboundAfterTourPacket packet) {
        NextStep next = packet.next();
        if (Followed.current() == null && Followed.isToBeDone(next.show(), next.arg())) {
            Followed.follow(Followed.picked(next.title(), next.show() == NextStep.Show.PATHS ? null : next.why(), next.show(), next.arg()));
        }
        Minecraft.getInstance().getToasts().addToast(new TipToast(next.icon(), Component.translatable("gui.arffornia.tutorial.after_tour", next.title()), ""));
    }

    /** A card opens now over the world or over a tutorial card it may replace; otherwise when the player closes their screen. */
    private void offer(Screen card) {
        Minecraft mc = Minecraft.getInstance();
        boolean isReplacing = mc.screen instanceof TutorialCardScreen open && (!(card instanceof TutorialCardScreen next) || next.kind().mayReplace(open.kind()));
        if (mc.screen == null || isReplacing || mc.screen instanceof TutorialMenuScreen && card instanceof TutorialMenuScreen) {
            mc.setScreen(card);
        } else {
            pendingCards.addLast(card);
        }
    }

    /** Opens the welcome card once the world is drawn, then the cards that waited. */
    void tick(Minecraft mc) {
        if (mc.screen == null) {
            askedGoal = null;
        }
        if (place != null && mc.player != null
                && (mc.player.level().dimension() != placeIn || place.box().getCenter().closerThan(mc.player.position(), PLACE_REACHED))) {
            place = null;
        }
        if (mc.player == null || mc.screen != null || mc.player.tickCount < 40 || TutorialCamera.active() || SceneRun.active()) {
            return;
        }
        if (!keysChecked) {
            keysChecked = true;
            if (ClientConfig.KEY_ALERT.get() && !BeginnerKeys.unset().isEmpty()) {
                mc.setScreen(new BeginnerKeysScreen());
                return;
            }
        }
        pendingCards.removeIf(waiting -> waiting instanceof TutorialCardScreen card && card.isStale());
        if (welcomePending) {
            welcomePending = false;
            mc.setScreen(new WelcomeScreen());
        } else if (!pendingCards.isEmpty()) {
            mc.setScreen(pendingCards.removeFirst());
        }
    }

    /** The player is in a tutorial's plot, where a step waits for them. */
    public boolean isInPlot() {
        return step != null && step.visible() && step.inPlot();
    }

    void closeChip() {
        chipUntil = 0;
        send(ServerboundTutorialRequestPacket.of(ServerboundTutorialRequestPacket.Request.CHIP_CLOSE));
    }

    public void reset() {
        Followed.follow(null);
        keysChecked = false;
        place = null;
        askedGoal = null;
        pointedAt = NEVER;
        step = null;
        stepClosed = false;
        TutorialTrail.reset();
        clear();
        chipUntil = 0;
        queuePosition = 0;
        welcomePending = false;
        pendingCards.clear();
        TutorialCamera.reset();
        CinematicBodies.reset();
    }

    /** For the screenshot harness: the state a packet would have set. */
    public void showForTests(@Nullable ClientboundTutorialStepPacket packet, long chipMillis, int queue, int minutes) {
        reset();
        if (packet != null) {
            step(packet);
        }
        chipUntil = chipMillis <= 0 ? 0 : Util.getMillis() + chipMillis;
        queuePosition = queue;
        queueMinutes = minutes;
    }

    static void send(CustomPacketPayload packet) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null && connection.hasChannel(packet)) {
            PacketDistributor.sendToServer(packet);
        }
    }

    public static void request(ServerboundTutorialRequestPacket.Request request, String arg) {
        send(new ServerboundTutorialRequestPacket(request, arg));
    }

    static void report(String trigger, String screen) {
        send(new ServerboundTutorialReportPacket(trigger, screen));
    }
}
