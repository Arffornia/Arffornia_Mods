package fr.thegostsniperfr.arffornia.client.playthrough;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialWidgetHost;
import fr.thegostsniperfr.arffornia.client.web.PlaythroughWeb;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeX11;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * What a human can do, and nothing else: real X11 key and mouse events through {@code xdotool} into the game window
 * (so key bindings, modifiers and screens see what a keyboard and mouse send), container clicks through the client
 * game mode, and read-only looks at client state. Runs on the playthrough thread; never on the client thread.
 */
final class Hands {
    static final class Blocked extends RuntimeException {
        Blocked(String reason) {
            super(reason);
        }
    }

    private static final double WALK_SPEED = 4.317;
    private static final long HUMAN_PAUSE_MS = 250;
    /** How far from the centre of a cell a walk may end: a view that only the centre has is no use. */
    private static final double WALK_END = 0.3;

    private final PlaythroughRun run;
    private final Minecraft mc = Minecraft.getInstance();
    private long window;
    final List<String> notes = new ArrayList<>();

    Hands(PlaythroughRun run) {
        this.run = run;
    }

    // ------------------------------------------------------------------ plumbing

    <T> T client(Supplier<T> work) {
        try {
            return mc.submit(work).get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof Blocked blocked) {
                throw blocked;
            }
            throw new Blocked("client thread: " + cause);
        }
    }

    void clientRun(Runnable work) {
        client(() -> {
            work.run();
            return null;
        });
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Blocked("interrupted");
        }
    }

    void frames(int count) {
        long target = run.frameCount() + count;
        long deadline = System.currentTimeMillis() + 10_000;
        while (run.frameCount() < target && System.currentTimeMillis() < deadline) {
            sleep(10);
        }
    }

    boolean waitFor(Supplier<Boolean> condition, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (client(condition)) {
                return true;
            }
            sleep(100);
        }
        return false;
    }

    private void xdo(String... args) {
        List<String> command = new ArrayList<>();
        command.add("xdotool");
        command.addAll(List.of(args));
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new Blocked("harness: xdotool hung: " + String.join(" ", args));
            }
            if (process.exitValue() != 0) {
                throw new Blocked("harness: xdotool failed (" + new String(process.getInputStream().readAllBytes()).trim() + "): " + String.join(" ", args));
            }
        } catch (java.io.IOException e) {
            throw new Blocked("harness: xdotool missing from PATH (run through `nix develop`): " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Blocked("interrupted");
        }
    }

    /** Gives the game window the X focus, as clicking on it would. */
    void focus() {
        window = client(() -> GLFWNativeX11.glfwGetX11Window(mc.getWindow().getWindow()));
        xdo("windowfocus", Long.toString(window));
        xdo("mousemove", "--window", Long.toString(window), "20", "20");
        sleep(300);
    }

    // ------------------------------------------------------------------ keys

    KeyMapping mapping(String name) {
        return client(() -> {
            for (KeyMapping key : mc.options.keyMappings) {
                if (key.getName().equals(name)) {
                    return key;
                }
            }
            throw new Blocked("no key binding named " + name);
        });
    }

    /** The binding as the player sees it in Controls and in the tutorial texts. */
    String keyLabel(String name) {
        KeyMapping key = mapping(name);
        return client(() -> key.getTranslatedKeyMessage().getString());
    }

    void press(String name) {
        hold(name, 90);
    }

    /** Presses the key the binding is set to now, with its modifier, for {@code ms}. */
    void hold(String name, long ms) {
        KeyMapping key = mapping(name);
        InputConstants.Key bound = client(key::getKey);
        KeyModifier modifier = client(key::getKeyModifier);
        if (bound.equals(InputConstants.UNKNOWN)) {
            throw new Blocked("key " + name + " is not bound");
        }
        run.action("key " + name + " (" + keyLabel(name) + ")" + (ms > 200 ? " held " + ms + " ms" : ""));
        if (bound.getType() == InputConstants.Type.MOUSE) {
            String button = switch (bound.getValue()) {
                case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "1";
                case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "3";
                case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "2";
                default -> Integer.toString(bound.getValue() + 1);
            };
            xdo("mousedown", button);
            sleep(ms);
            xdo("mouseup", button);
        } else {
            String combo = switch (modifier) {
                case CONTROL -> "ctrl+";
                case SHIFT -> "shift+";
                case ALT -> "alt+";
                default -> "";
            } + xKey(bound.getValue());
            xdo("keydown", combo);
            sleep(ms);
            xdo("keyup", combo);
        }
        frames(2);
    }

    /** A player closes what is open before walking or clicking in the world. */
    void closeScreens() {
        for (int i = 0; i < 3 && client(() -> mc.screen != null); i++) {
            escape();
        }
    }

    void escape() {
        run.action("key Escape");
        xdo("key", "Escape");
        frames(3);
        sleep(HUMAN_PAUSE_MS);
    }

    void type(String text) {
        run.action("type \"" + text + "\"");
        xdo("type", "--delay", "40", text);
        xdo("key", "Return");
        frames(2);
    }

    static String xKey(int glfw) {
        if (glfw >= GLFW.GLFW_KEY_A && glfw <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) ('a' + glfw - GLFW.GLFW_KEY_A));
        }
        if (glfw >= GLFW.GLFW_KEY_0 && glfw <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) ('0' + glfw - GLFW.GLFW_KEY_0));
        }
        if (glfw >= GLFW.GLFW_KEY_F1 && glfw <= GLFW.GLFW_KEY_F12) {
            return "F" + (glfw - GLFW.GLFW_KEY_F1 + 1);
        }
        if (glfw >= GLFW.GLFW_KEY_KP_0 && glfw <= GLFW.GLFW_KEY_KP_9) {
            return "KP_" + (glfw - GLFW.GLFW_KEY_KP_0);
        }
        String name = Map.ofEntries(Map.entry(GLFW.GLFW_KEY_SPACE, "space"), Map.entry(GLFW.GLFW_KEY_ESCAPE, "Escape"),
                Map.entry(GLFW.GLFW_KEY_ENTER, "Return"), Map.entry(GLFW.GLFW_KEY_TAB, "Tab"), Map.entry(GLFW.GLFW_KEY_BACKSPACE, "BackSpace"),
                Map.entry(GLFW.GLFW_KEY_LEFT_SHIFT, "Shift_L"), Map.entry(GLFW.GLFW_KEY_RIGHT_SHIFT, "Shift_R"),
                Map.entry(GLFW.GLFW_KEY_LEFT_CONTROL, "Control_L"), Map.entry(GLFW.GLFW_KEY_RIGHT_CONTROL, "Control_R"),
                Map.entry(GLFW.GLFW_KEY_LEFT_ALT, "Alt_L"), Map.entry(GLFW.GLFW_KEY_RIGHT_ALT, "Alt_R"), Map.entry(GLFW.GLFW_KEY_UP, "Up"),
                Map.entry(GLFW.GLFW_KEY_DOWN, "Down"), Map.entry(GLFW.GLFW_KEY_LEFT, "Left"), Map.entry(GLFW.GLFW_KEY_RIGHT, "Right"),
                Map.entry(GLFW.GLFW_KEY_SLASH, "slash"), Map.entry(GLFW.GLFW_KEY_GRAVE_ACCENT, "grave"), Map.entry(GLFW.GLFW_KEY_MINUS, "minus"),
                Map.entry(GLFW.GLFW_KEY_EQUAL, "equal"), Map.entry(GLFW.GLFW_KEY_PERIOD, "period"), Map.entry(GLFW.GLFW_KEY_COMMA, "comma"),
                Map.entry(GLFW.GLFW_KEY_SEMICOLON, "semicolon"), Map.entry(GLFW.GLFW_KEY_APOSTROPHE, "apostrophe"),
                Map.entry(GLFW.GLFW_KEY_LEFT_BRACKET, "bracketleft"), Map.entry(GLFW.GLFW_KEY_RIGHT_BRACKET, "bracketright"),
                Map.entry(GLFW.GLFW_KEY_BACKSLASH, "backslash"), Map.entry(GLFW.GLFW_KEY_DELETE, "Delete"), Map.entry(GLFW.GLFW_KEY_HOME, "Home"),
                Map.entry(GLFW.GLFW_KEY_END, "End"), Map.entry(GLFW.GLFW_KEY_PAGE_UP, "Prior"), Map.entry(GLFW.GLFW_KEY_PAGE_DOWN, "Next"),
                Map.entry(GLFW.GLFW_KEY_INSERT, "Insert"), Map.entry(GLFW.GLFW_KEY_CAPS_LOCK, "Caps_Lock")).get(glfw);
        if (name == null) {
            throw new Blocked("harness: no X key name for GLFW key " + glfw);
        }
        return name;
    }

    // ------------------------------------------------------------------ mouse on screens

    private void clickGui(double guiX, double guiY, String what) {
        double scale = client(() -> mc.getWindow().getGuiScale());
        long px = Math.round(guiX * scale);
        long py = Math.round(guiY * scale);
        run.action("click " + what + " at " + px + "," + py);
        xdo("mousemove", "--window", Long.toString(window), Long.toString(px), Long.toString(py));
        frames(3);
        xdo("mousedown", "1");
        frames(1);
        xdo("mouseup", "1");
        frames(3);
        sleep(HUMAN_PAUSE_MS);
    }

    /** Rests the pointer on {@code id} in the open container, the player's own first, as before a key that acts on the item under it. */
    void pointAt(String id) {
        requireContainer();
        List<Integer> shown = new ArrayList<>(slots(true, item(id)));
        shown.addAll(slots(false, item(id)));
        if (shown.isEmpty()) {
            throw new Blocked("the open screen shows no " + id + " to point at");
        }
        long[] at = client(() -> {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) mc.screen;
            Slot slot = screen.getMenu().getSlot(shown.getFirst());
            double scale = mc.getWindow().getGuiScale();
            return new long[] {Math.round((screen.getGuiLeft() + slot.x + 8) * scale), Math.round((screen.getGuiTop() + slot.y + 8) * scale)};
        });
        run.action("point at " + id);
        xdo("mousemove", "--window", Long.toString(window), Long.toString(at[0]), Long.toString(at[1]));
        frames(3);
        sleep(HUMAN_PAUSE_MS);
    }

    /** Clicks the text the player reads on the current screen; the topmost exact match wins over a partial one. */
    void clickText(String text, long timeoutMs) {
        String want = text.toLowerCase(Locale.ROOT).trim();
        long deadline = System.currentTimeMillis() + timeoutMs;
        ScreenText.Drawn found = null;
        while (found == null && System.currentTimeMillis() < deadline) {
            frames(2);
            List<ScreenText.Drawn> drawn = ScreenText.lastFrame();
            for (ScreenText.Drawn d : drawn) {
                if (d.text().toLowerCase(Locale.ROOT).trim().equals(want)) {
                    found = d;
                }
            }
            if (found == null) {
                for (ScreenText.Drawn d : drawn) {
                    if (d.text().toLowerCase(Locale.ROOT).contains(want)) {
                        found = d;
                    }
                }
            }
        }
        if (found == null) {
            throw new Blocked("no text \"" + text + "\" on screen " + run.screenName());
        }
        clickGui(found.centerX(), found.centerY(), "\"" + found.text() + "\"");
    }

    /** Clicks the {@code text} on the row of a list that is named {@code row}. */
    void clickTextBeside(String row, String text) {
        waitFor(() -> named(row).findAny().isPresent() && named(text).findAny().isPresent(), 5000);
        ScreenText.Drawn title = named(row).findFirst().orElseThrow(() -> new Blocked("no row \"" + row + "\" on screen " + run.screenName()));
        ScreenText.Drawn found = named(text).min(Comparator.comparingDouble(d -> Math.abs(d.centerY() - title.centerY())))
                .orElseThrow(() -> new Blocked("no text \"" + text + "\" on screen " + run.screenName()));
        clickGui(found.centerX(), found.centerY(), "\"" + found.text() + "\" of \"" + row + "\"");
    }

    private static java.util.stream.Stream<ScreenText.Drawn> named(String text) {
        return ScreenText.lastFrame().stream().filter(d -> d.text().trim().equalsIgnoreCase(text));
    }

    /** A widget a tutorial outlines by id ({@code highlight widget}), clicked at its centre. */
    void clickWidget(String id) {
        int[] box = client(() -> mc.screen instanceof TutorialWidgetHost host ? host.tutorialWidget(id) : null);
        if (box == null) {
            throw new Blocked("no widget \"" + id + "\" on screen " + run.screenName());
        }
        String disabled = client(() -> {
            for (var child : mc.screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.visible && widget.getX() == box[0] && widget.getY() == box[1] && !widget.active) {
                    return widget.getMessage().getString();
                }
            }
            return null;
        });
        if (disabled != null) {
            run.shot("disabled-" + id);
            throw new Blocked("the \"" + disabled + "\" button is greyed out");
        }
        clickGui(box[0] + box[2] / 2.0, box[1] + box[3] / 2.0, "widget " + id);
    }

    // ------------------------------------------------------------------ the progression page

    String web(String expression, long timeoutMs) {
        try {
            return client(() -> PlaythroughWeb.eval(expression)).get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Blocked blocked) {
            throw blocked;
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new Blocked("progression page did not answer: " + cause.getMessage());
        }
    }

    /**
     * Stands in for the website's answer to {@code /api/embed/progression/state} (a fixture: that endpoint needs a real
     * website token, so the page would show no player): the page's own fetch of that URL gets {@code stateJson},
     * then the page refreshes as it does when the game shows it.
     */
    void webPlayerState(String stateJson) {
        String answer = web("(() => { window.__arfforniaPlayerState = " + stateJson + ";"
                + " if (!window.__arfforniaFetch) { window.__arfforniaFetch = window.fetch;"
                + "  window.fetch = (url, init) => String(url).includes('/api/embed/progression/state')"
                + "   ? Promise.resolve(new Response(JSON.stringify(window.__arfforniaPlayerState), {status: 200, headers: {'Content-Type': 'application/json'}}))"
                + "   : window.__arfforniaFetch(url, init); }"
                + " window.dispatchEvent(new Event('arffornia:shown')); return 'ok'; })()", 5000);
        if (!"ok".equals(answer)) {
            throw new Blocked("player state fixture not installed: " + answer);
        }
        frames(20);
    }

    /** What the page shows: its loading state and visible text. */
    JsonObject webState() {
        String answer = web("JSON.stringify({url: location.href, ready: document.getElementById('progression-root')?.dataset.ready ?? null,"
                + " marked: document.querySelectorAll('.is-mark-tutorial').length,"
                + " text: (document.body ? document.body.innerText : '').replace(/\\s+/g, ' ').slice(0, 1500)})", 5000);
        return JsonParser.parseString(answer).getAsJsonObject();
    }

    void webWaitReady(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        JsonObject state = null;
        String last = "";
        while (System.currentTimeMillis() < deadline) {
            try {
                state = webState();
                String ready = state.has("ready") && !state.get("ready").isJsonNull() ? state.get("ready").getAsString() : "";
                if (ready.equals("true") || ready.equals("error")) {
                    run.note("page ready=" + ready + " at " + state.get("url").getAsString());
                    if (ready.equals("error")) {
                        throw new Blocked("progression page shows an error: " + state.get("text").getAsString());
                    }
                    return;
                }
            } catch (Blocked blocked) {
                if (blocked.getMessage().startsWith("progression page shows")) {
                    throw blocked;
                }
                last = blocked.getMessage();
            }
            sleep(500);
        }
        throw new Blocked("progression page never finished loading" + (state != null ? ": " + state.get("text").getAsString() : last.isEmpty() ? "" : ": " + last));
    }

    /** Clicks the visible element of the page whose text is {@code text}, through the screen like the mouse. */
    void webClick(String text, long timeoutMs) {
        String quoted = new com.google.gson.JsonPrimitive(text.toLowerCase(Locale.ROOT)).toString();
        String finder = "(() => { const want = " + quoted + "; let best = null;"
                + " for (const el of document.querySelectorAll('body *')) {"
                + "  const leaf = el.children.length === 0 || el.tagName === 'BUTTON' || el.tagName === 'text';"
                + "  if (!leaf) continue;"
                + "  const t = (el.textContent || '').replace(/\\s+/g, ' ').trim().toLowerCase(); if (!t || !t.includes(want)) continue;"
                + "  const r = el.getBoundingClientRect(); if (r.width < 1 || r.height < 1) continue;"
                + "  if (r.right < 0 || r.bottom < 0 || r.left > innerWidth || r.top > innerHeight) continue;"
                + "  const cs = getComputedStyle(el); if (cs.visibility === 'hidden' || cs.display === 'none' || +cs.opacity === 0) continue;"
                + "  const top = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);"
                + "  const group = el.closest('g, button, a, [role=button]');"
                + "  const covered = !(top && (top === el || el.contains(top) || top.contains(el) || (group && group.contains(top))));"
                + "  const button = el.closest('button');"
                + "  const score = (t === want ? 0 : 1e9) + (covered ? 1e10 : 0) + r.width * r.height;"
                + "  if (!best || score < best.score) best = {score, x: r.left, y: r.top, w: r.width, h: r.height, tag: el.tagName, text: t.slice(0, 80),"
                + "   covered, disabled: !!(button && button.disabled)};"
                + " }"
                + " return JSON.stringify(best ? Object.assign(best, {vw: innerWidth, vh: innerHeight}) : {none: true, vw: innerWidth, vh: innerHeight}); })()";
        long deadline = System.currentTimeMillis() + timeoutMs;
        JsonObject hit = null;
        while (System.currentTimeMillis() < deadline) {
            hit = JsonParser.parseString(web(finder, 5000)).getAsJsonObject();
            if (!hit.has("none")) {
                break;
            }
            sleep(500);
        }
        if (hit == null || hit.has("none")) {
            throw new Blocked("the progression page shows no \"" + text + "\"");
        }
        if (hit.get("disabled").getAsBoolean()) {
            throw new Blocked("the page's \"" + hit.get("text").getAsString() + "\" button is disabled");
        }
        if (hit.get("covered").getAsBoolean()) {
            throw new Blocked("\"" + text + "\" is covered by another element of the page");
        }
        double vw = hit.get("vw").getAsDouble();
        double vh = hit.get("vh").getAsDouble();
        double cssX = hit.get("x").getAsDouble() + hit.get("w").getAsDouble() / 2;
        double cssY = hit.get("y").getAsDouble() + hit.get("h").getAsDouble() / 2;
        int[] gui = client(() -> new int[] {mc.screen == null ? 0 : mc.screen.width, mc.screen == null ? 0 : mc.screen.height});
        clickGui(cssX / vw * gui[0], cssY / vh * gui[1], "page \"" + hit.get("text").getAsString() + "\" (" + hit.get("tag").getAsString() + ")");
    }

    /**
     * Presses and releases {@code xKey} (an X key name or key code), then turns the wheel over the page's header: no
     * wheel event may reach the page with Ctrl held. The page ignores Ctrl+wheel, so its size would tell nothing.
     */
    void webWheelAfterKey(String xKey) {
        web("(() => { if (!window.__arfforniaWheelCtrl) addEventListener('wheel', e => window.__arfforniaWheelCtrl.push(e.ctrlKey), {capture: true, passive: true});"
                + " window.__arfforniaWheelCtrl = []; return 'ok'; })()", 5000);
        int[] window = client(() -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        JsonObject at = JsonParser.parseString(web("(() => { const r = document.querySelector('.arf-pg__top').getBoundingClientRect();"
                + " return JSON.stringify({x: (r.left + r.width / 2) / innerWidth, y: (r.top + r.height / 2) / innerHeight}); })()", 5000)).getAsJsonObject();
        run.action("press and release " + xKey + ", then wheel over the page's header");
        xdo("mousemove", "--window", Long.toString(this.window), Long.toString(Math.round(at.get("x").getAsDouble() * window[0])),
                Long.toString(Math.round(at.get("y").getAsDouble() * window[1])));
        xdo("keydown", xKey);
        sleep(HUMAN_PAUSE_MS);
        xdo("keyup", xKey);
        frames(3);
        for (int i = 0; i < 3; i++) {
            xdo("click", "4");
            frames(3);
        }
        sleep(1000);
        List<Boolean> ctrlHeld = JsonParser.parseString(web("JSON.stringify(window.__arfforniaWheelCtrl)", 5000)).getAsJsonArray().asList().stream()
                .map(JsonElement::getAsBoolean).toList();
        run.note("ctrlKey of the page's wheel events after " + xKey + ": " + ctrlHeld);
        if (ctrlHeld.isEmpty()) {
            throw new Blocked("no wheel event reached the page after " + xKey);
        }
        if (ctrlHeld.contains(true)) {
            throw new Blocked("the page still gets Ctrl with the wheel after " + xKey + " was released: " + ctrlHeld);
        }
    }

    // ------------------------------------------------------------------ looking and the world

    private Vec3 eye() {
        return client(() -> mc.player.getEyePosition());
    }

    private boolean pointerTurns = true;

    /** Turns the view like the mouse does (relative pointer motion), closing the loop on the player's real rotation. */
    void lookAt(Vec3 point) {
        for (int i = 0; i < 60; i++) {
            if (turnToward(point, Sight.TURN_TOLERANCE, 30)) {
                return;
            }
        }
        throw new Blocked("could not turn toward " + fmt(point));
    }

    /** One mouse movement toward {@code point}; true when already within {@code tolerance} degrees. */
    private boolean turnToward(Vec3 point, float tolerance, float maxStep) {
        float[] delta = client(() -> {
            Vec3 d = point.subtract(mc.player.getEyePosition());
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            float pitch = (float) (-(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
            return new float[] {Mth.wrapDegrees(yaw - mc.player.getYRot()), pitch - mc.player.getXRot()};
        });
        if (Math.abs(delta[0]) < tolerance && Math.abs(delta[1]) < tolerance) {
            return true;
        }
        float stepYaw = Mth.clamp(delta[0], -maxStep, maxStep);
        float stepPitch = Mth.clamp(delta[1], -maxStep, maxStep);
        if (pointerTurns) {
            double sens = client(() -> mc.options.sensitivity().get()) * 0.6 + 0.2;
            double perPixel = sens * sens * sens * 8.0 * 0.15;
            float[] before = client(() -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
            xdo("mousemove_relative", "--", Long.toString(Math.round(stepYaw / perPixel)), Long.toString(Math.round(stepPitch / perPixel)));
            frames(3);
            float[] after = client(() -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
            if (before[0] != after[0] || before[1] != after[1]) {
                return false;
            }
            pointerTurns = false;
            note("pointer motion did not turn the view (the game does not grab the mouse under Xvfb without a window manager); turned with Entity.turn, the call the mouse handler makes");
        }
        double dx = stepYaw / 0.15;
        double dy = stepPitch / 0.15;
        clientRun(() -> mc.player.turn(dx, dy));
        frames(1);
        return false;
    }

    void note(String note) {
        if (!notes.contains(note)) {
            notes.add(note);
            run.note(note);
        }
    }

    BlockHitResult crosshair() {
        frames(2);
        return client(() -> mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null);
    }

    /** Aims at {@code pos} from where the player stands; the crosshair must land on it. */
    private void aimAt(BlockPos pos) {
        for (int attempt = 0; attempt < 3; attempt++) {
            Vec3 aim = client(() -> aimPoint(mc.player.getEyePosition(), pos, null));
            if (aim == null) {
                break;
            }
            lookAt(aim);
            BlockHitResult hit = crosshair();
            if (hit != null && hit.getBlockPos().equals(pos)) {
                return;
            }
        }
        Vec3 eye = eye();
        throw new Blocked("block " + pos.toShortString() + " not reachable or not visible from where the player stands, eyes at "
                + String.format(Locale.ROOT, "(%.2f, %.2f, %.2f), %.1f blocks away", eye.x, eye.y, eye.z, Vec3.atCenterOf(pos).distanceTo(eye)));
    }

    void use(BlockPos pos) {
        closeScreens();
        for (int attempt = 0; attempt < 3 && !client(() -> seesNow(mc.player.getEyePosition(), pos, null)); attempt++) {
            goWhereVisible(pos);
        }
        aimAt(pos);
        run.shot("aim");
        press("key.use");
        sleep(HUMAN_PAUSE_MS);
    }

    /** Uses the controller at {@code pos} again and again, as long as each use puts a block of the inventory in its place. */
    void useWhileItPlaces(BlockPos pos) {
        use(pos);
        for (int idle = 0; idle < 3; ) {
            int before = client(this::carried);
            press("key.use");
            idle = waitFor(() -> carried() < before, 600) ? 0 : idle + 1;
        }
    }

    private int carried() {
        return mc.player.getInventory().items.stream().mapToInt(ItemStack::getCount).sum();
    }

    /** Uses the held item on {@code pos} again every few seconds until the player holds {@code id}, as someone waiting for a tank does. */
    void retryUse(BlockPos pos, String id, long timeoutMs) {
        Item wanted = item(id);
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            use(pos);
            if (waitFor(() -> mc.player.getInventory().contains(new ItemStack(wanted)), 4000)) {
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new Blocked("no " + id + " after " + timeoutMs / 1000 + " s of trying at " + pos.toShortString());
            }
        }
    }

    /**
     * Puts the held block at {@code pos} by clicking a face of a solid neighbour, like a player would: any, or the one
     * on the side {@code only}, sneaking, for a block that points at what it is placed against.
     */
    void place(BlockPos pos, @Nullable Direction only) {
        closeScreens();
        if (client(() -> !mc.level.getBlockState(pos).canBeReplaced())) {
            throw new Blocked("cannot place at " + pos.toShortString() + ": " + client(() -> mc.level.getBlockState(pos)) + " is already there");
        }
        for (int attempt = 0; attempt < 3 && !client(() -> canPlaceFromHere(pos, only)); attempt++) {
            walkPath(findPath(cell -> !cell.equals(mc.player.blockPosition()) && !cell.equals(pos) && !cell.above().equals(pos) && canPlaceFromAnywhereIn(cell, pos, only),
                    "a spot from where a face next to " + pos.toShortString() + " can be clicked"));
        }
        if (only == null) {
            clickANeighbourOf(pos, Direction.values());
            return;
        }
        String sneak = keyboardKey(mc.options.keyShift, "sneak");
        xdo("keydown", sneak);
        try {
            waitFor(() -> mc.player.isCrouching(), 1000);
            sleep(HUMAN_PAUSE_MS);
            clickANeighbourOf(pos, only);
        } finally {
            xdo("keyup", sneak);
        }
    }

    private void clickANeighbourOf(BlockPos pos, Direction... sides) {
        Item held = client(() -> mc.player.getMainHandItem().getItem());
        for (Direction side : sides) {
            BlockPos against = pos.relative(side);
            boolean solid = client(() -> !mc.level.getBlockState(against).isAir() && !mc.level.getBlockState(against).canBeReplaced());
            if (!solid) {
                continue;
            }
            Direction face = side.getOpposite();
            Vec3 aim = client(() -> aimPoint(mc.player.getEyePosition(), against, face));
            if (aim == null) {
                continue;
            }
            lookAt(aim);
            BlockHitResult hit = crosshair();
            if (hit != null && hit.getBlockPos().equals(against) && hit.getDirection() == face) {
                run.shot("aim");
                press("key.use");
                if (!waitFor(() -> holds(pos, held) && !awaitsServer(pos), 5000)) {
                    throw new Blocked("the block was not placed at " + pos.toShortString() + " (refused by the game), "
                            + client(() -> mc.level.getBlockState(pos)) + " is there");
                }
                return;
            }
        }
        throw new Blocked("no visible face to place against at " + pos.toShortString() + " from where the player stands");
    }

    /** Walks a path the player can see (around obstacles, up single blocks) to within {@code within} blocks. */
    void walkTo(Vec3 target, double within) {
        if (horizontal(target) <= within) {
            return;
        }
        walkPath(findPath(cell -> Math.hypot(cell.getX() + 0.5 - target.x, cell.getZ() + 0.5 - target.z) <= within
                && Math.abs(cell.getY() - target.y) <= 3, "a spot within " + within + " blocks of " + fmt(target)));
    }

    /** Client thread. */
    private boolean holds(BlockPos pos, Item placed) {
        return mc.level.getBlockState(pos).getBlock().asItem() == placed;
    }

    /** Client thread. The client shows a placed block at once and takes it back when the server refuses it: until the answer, it proves nothing. */
    private boolean awaitsServer(BlockPos pos) {
        try {
            Field handler = ClientLevel.class.getDeclaredField("blockStatePredictionHandler");
            Field unanswered = BlockStatePredictionHandler.class.getDeclaredField("serverVerifiedStates");
            handler.setAccessible(true);
            unanswered.setAccessible(true);
            return ((Long2ObjectMap<?>) unanswered.get(handler.get(mc.level))).containsKey(pos.asLong());
        } catch (ReflectiveOperationException e) {
            throw new Blocked("harness: cannot read the placements the server has not answered: " + e);
        }
    }

    /** Client thread. The game refuses a block where the player's body is. */
    private boolean canPlaceFromHere(BlockPos pos, @Nullable Direction only) {
        return !mc.player.getBoundingBox().intersects(new AABB(pos)) && canPlaceNow(mc.player.position(), pos, only);
    }

    /** Client thread. */
    private boolean canPlaceFromAnywhereIn(BlockPos cell, BlockPos pos, @Nullable Direction only) {
        Vec3 feet = Vec3.atBottomCenterOf(cell);
        return canPlaceNow(feet, pos, only) && Direction.Plane.HORIZONTAL.stream().allMatch(aside -> canPlaceNow(feet.relative(aside, WALK_END), pos, only));
    }

    /** Client thread. */
    private boolean canPlaceNow(Vec3 feet, BlockPos pos, @Nullable Direction only) {
        return Sight.canPlaceFrom(this::cast, against -> !mc.level.getBlockState(against).canBeReplaced(), feet, pos, only);
    }

    /** Client thread. */
    private boolean seesNow(Vec3 eye, BlockPos pos, @Nullable Direction onlyFace) {
        return aimPoint(eye, pos, onlyFace) != null;
    }

    /** Client thread. */
    @Nullable
    private Vec3 aimPoint(Vec3 eye, BlockPos pos, @Nullable Direction onlyFace) {
        return Sight.aimPoint(this::cast, eye, pos, onlyFace);
    }

    private BlockHitResult cast(Vec3 from, Vec3 to) {
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
    }

    /** Never the cell the player is in: the block is out of view from where they stand in it. */
    private void goWhereVisible(BlockPos pos) {
        walkPath(findPath(cell -> !cell.equals(mc.player.blockPosition()) && seesFromAnywhereIn(cell, pos),
                "a spot from where " + pos.toShortString() + " is in reach and in view"));
    }

    /** Client thread. */
    private boolean seesFromAnywhereIn(BlockPos cell, BlockPos pos) {
        Vec3 eye = Vec3.atBottomCenterOf(cell).add(0, Sight.EYE_HEIGHT, 0);
        return seesNow(eye, pos, null) && Direction.Plane.HORIZONTAL.stream().allMatch(side -> seesNow(eye.relative(side, WALK_END), pos, null));
    }

    private boolean free(BlockPos pos) {
        return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
    }

    private boolean standable(BlockPos feet) {
        return free(feet) && free(feet.above()) && !free(feet.below());
    }

    /** Breadth-first over the blocks the player can stand on, as a player picks a way through what they see. */
    private List<BlockPos> findPath(java.util.function.Predicate<BlockPos> goal, String what) {
        List<BlockPos> path = client(() -> {
            BlockPos start = mc.player.blockPosition();
            if (!standable(start) && standable(start.above())) {
                start = start.above();
            }
            java.util.Map<BlockPos, BlockPos> parent = new java.util.HashMap<>();
            java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
            parent.put(start, start);
            queue.add(start);
            java.util.Set<BlockPos> goals = new java.util.HashSet<>();
            while (!queue.isEmpty() && parent.size() < 30_000) {
                BlockPos at = queue.poll();
                if (goal.test(at)) {
                    List<BlockPos> out = new ArrayList<>();
                    for (BlockPos p = at; !p.equals(start); p = parent.get(p)) {
                        out.addFirst(p);
                    }
                    return out;
                }
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    for (int dy : new int[] {0, 1, -1}) {
                        BlockPos next = at.relative(dir).above(dy);
                        if (parent.containsKey(next) || next.distManhattan(start) > 64) {
                            continue;
                        }
                        if (dy == 1 && !free(at.above(2))) {
                            continue;
                        }
                        if (dy == -1 && !free(at.relative(dir).above())) {
                            continue;
                        }
                        if (standable(next)) {
                            parent.put(next, at);
                            queue.add(next);
                        }
                    }
                }
            }
            return null;
        });
        if (path == null) {
            throw new Blocked("no walkable way to " + what);
        }
        return path;
    }

    /**
     * Holds the forward key and steers with the mouse along the path; jumps onto higher blocks; a human time budget.
     * The budget and the stall check count client ticks, not wall time: under llvmpipe on a shared CI runner the game
     * runs slower than real time and hitches for up to a second, which slows the player and the clock alike.
     */
    private void walkPath(List<BlockPos> path) {
        if (path.isEmpty()) {
            return;
        }
        closeScreens();
        BlockPos end = path.getLast();
        double length = path.size();
        long budgetTicks = (long) ((length / WALK_SPEED) * 40) + 100;
        String forward = forwardCombo();
        run.action("walk " + path.size() + " blocks to " + end.toShortString());
        long began = System.currentTimeMillis();
        int beganTick = client(() -> mc.player.tickCount);
        int index = 0;
        int bestIndex = -1;
        double best = Double.MAX_VALUE;
        int lastProgress = beganTick;
        try {
            xdo("keydown", forward);
            while (index < path.size()) {
                BlockPos waypoint = path.get(index);
                Vec3 centre = Vec3.atBottomCenterOf(waypoint);
                double d = horizontal(centre);
                if (d < (index == path.size() - 1 ? WALK_END : 0.7)) {
                    index++;
                    continue;
                }
                int now = client(() -> mc.player.tickCount);
                if (index != bestIndex || d < best - 0.05) {
                    bestIndex = index;
                    best = d;
                    lastProgress = now;
                } else if (now - lastProgress > 12) {
                    // The gradual turn lets the body catch a pillar corner; a player who bumps into one looks straight at
                    // where they are going and walks on.
                    xdo("keyup", forward);
                    lookAt(new Vec3(centre.x, eye().y, centre.z));
                    xdo("keydown", forward);
                    lastProgress = client(() -> mc.player.tickCount);
                }
                if (now - beganTick > budgetTicks) {
                    throw new Blocked("walking took longer than a human budget (" + budgetTicks + " ticks, " + (System.currentTimeMillis() - began)
                            + " ms), still " + (path.size() - index) + " blocks to go; " + client(() -> String.format(Locale.ROOT,
                            "player at %s, next waypoint %s, forward key down %s, forward impulse %.2f, screen %s",
                            fmt(mc.player.position()), waypoint.toShortString(), mc.options.keyUp.isDown(), mc.player.input.forwardImpulse,
                            mc.screen == null ? "none" : mc.screen.getClass().getSimpleName())));
                }
                double feet = client(() -> mc.player.getY());
                boolean stepsUp = waypoint.getY() > feet + 0.5;
                if (index == path.size() - 1 && d < 1.2 && !stepsUp) {
                    xdo("keyup", forward);
                    lookAt(new Vec3(centre.x, eye().y, centre.z));
                    xdo("keydown", forward);
                    sleep(Math.max(30, (long) (d * 120)));
                    xdo("keyup", forward);
                    frames(4);
                    continue;
                }
                if (stepsUp && client(() -> mc.player.onGround())) {
                    // Held until the player leaves the ground, as a player does: the game reads the jump key once per
                    // tick, and a tap shorter than a tick is lost when press and release land in the same frame
                    // (often at the 30 to 40 fps a software-rendered CI runner draws).
                    String jump = keyboardKey(mc.options.keyJump, "jump");
                    xdo("keydown", jump);
                    try {
                        waitFor(() -> !mc.player.onGround(), 500);
                    } finally {
                        xdo("keyup", jump);
                    }
                }
                // The whole correction at once: a few degrees per loop turn the player in a circle around the waypoint
                // when a loop takes several frames (5 to 6 at the 30 to 40 fps of a software-rendered CI runner).
                turnToward(new Vec3(centre.x, eye().y, centre.z), 4f, 180);
                sleep(30);
            }
            int ticks = client(() -> mc.player.tickCount) - beganTick;
            note("walked in " + ticks + " ticks, " + (System.currentTimeMillis() - began) + " ms");
        } finally {
            xdo("keyup", forward);
            frames(2);
        }
    }

    private String forwardCombo() {
        return keyboardKey(mc.options.keyUp, "forward");
    }

    private String keyboardKey(KeyMapping mapping, String what) {
        InputConstants.Key bound = client(mapping::getKey);
        if (bound.getType() != InputConstants.Type.KEYSYM) {
            throw new Blocked(what + " is bound to a mouse button");
        }
        return xKey(bound.getValue());
    }

    private double horizontal(Vec3 target) {
        Vec3 p = client(() -> mc.player.position());
        return Math.sqrt((p.x - target.x) * (p.x - target.x) + (p.z - target.z) * (p.z - target.z));
    }

    static String fmt(Vec3 v) {
        return String.format(Locale.ROOT, "(%.1f, %.1f, %.1f)", v.x, v.y, v.z);
    }

    // ------------------------------------------------------------------ inventory and containers

    static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            throw new Blocked("unknown item " + id);
        }
        return BuiltInRegistries.ITEM.get(key);
    }

    private void slotClick(int slot, int button, ClickType type, String what) {
        run.action(what);
        clientRun(() -> {
            AbstractContainerMenu menu = mc.player.containerMenu;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
        });
        frames(2);
        sleep(120);
    }

    private List<Integer> slots(boolean playerSide, Item item) {
        return client(() -> {
            List<Integer> found = new ArrayList<>();
            AbstractContainerMenu menu = mc.player.containerMenu;
            for (int i = 0; i < menu.slots.size(); i++) {
                Slot slot = menu.slots.get(i);
                boolean mine = slot.container instanceof Inventory;
                if (mine == playerSide && slot.hasItem() && (item == null || slot.getItem().is(item))) {
                    found.add(i);
                }
            }
            return found;
        });
    }

    /** Shift-clicks every stack of the open container into the inventory. */
    void takeAll(@Nullable String only) {
        requireContainer();
        List<Integer> theirs = slots(false, only == null ? null : item(only));
        if (theirs.isEmpty()) {
            throw new Blocked("the open container has nothing to take" + (only == null ? "" : ": no " + only));
        }
        for (int slot : theirs) {
            slotClick(slot, 0, ClickType.QUICK_MOVE, "shift-click container slot " + slot);
        }
    }

    /** Shift-clicks the player's stacks of these items into the open container. */
    void deposit(List<String> items) {
        requireContainer();
        for (String id : items) {
            List<Integer> mine = slots(true, item(id));
            if (mine.isEmpty()) {
                throw new Blocked("the player has no " + id + " to put in");
            }
            for (int slot : mine) {
                slotClick(slot, 0, ClickType.QUICK_MOVE, "shift-click " + id + " into the container");
            }
        }
    }

    /** Lays the pattern into the 3x3 grid of an open crafting table one item per right-click, then shift-clicks the result. */
    void craft(List<String> pattern, Map<Character, String> key, String result) {
        requireContainer();
        Map<String, List<Integer>> cells = new java.util.LinkedHashMap<>();
        for (int row = 0; row < pattern.size(); row++) {
            for (int col = 0; col < pattern.get(row).length(); col++) {
                char c = pattern.get(row).charAt(col);
                if (c != ' ') {
                    cells.computeIfAbsent(key.get(c), k -> new ArrayList<>()).add(1 + row * 3 + col);
                }
            }
        }
        for (var entry : cells.entrySet()) {
            int remaining = entry.getValue().size();
            int index = 0;
            while (remaining > 0) {
                List<Integer> source = slots(true, item(entry.getKey()));
                if (source.isEmpty()) {
                    throw new Blocked("not enough " + entry.getKey() + " for the recipe");
                }
                int from = source.getFirst();
                int count = client(() -> mc.player.containerMenu.getSlot(from).getItem().getCount());
                slotClick(from, 0, ClickType.PICKUP, "pick up " + entry.getKey());
                for (int i = 0; i < Math.min(count, remaining); i++) {
                    slotClick(entry.getValue().get(index++), 1, ClickType.PICKUP, "right-click grid");
                }
                remaining -= Math.min(count, remaining);
                slotClick(from, 0, ClickType.PICKUP, "put the rest back");
            }
        }
        Item wanted = item(result);
        if (!waitFor(() -> mc.player.containerMenu.getSlot(0).getItem().is(wanted), 3000)) {
            throw new Blocked("the grid shows no " + result + " (pattern refused)");
        }
        run.shot("grid");
        slotClick(0, 0, ClickType.QUICK_MOVE, "shift-click the result");
        if (!waitFor(() -> mc.player.getInventory().contains(new ItemStack(wanted)), 3000)) {
            throw new Blocked("the crafted " + result + " did not reach the inventory");
        }
    }

    /** Puts the item in hand: its hotbar key, or swapped from the inventory screen into the selected hotbar slot. */
    void select(String id) {
        closeScreens();
        Item wanted = item(id);
        int slot = client(() -> {
            Inventory inv = mc.player.getInventory();
            for (int i = 0; i < inv.items.size(); i++) {
                if (inv.items.get(i).is(wanted)) {
                    return i;
                }
            }
            return -1;
        });
        if (slot < 0) {
            throw new Blocked("the player has no " + id);
        }
        if (slot < 9) {
            press("key.hotbar." + (slot + 1));
            if (!waitFor(() -> mc.player.getMainHandItem().is(wanted), 2000)) {
                throw new Blocked("pressing hotbar " + (slot + 1) + " did not put " + id + " in hand");
            }
            return;
        }
        press("key.inventory");
        if (!waitFor(() -> mc.screen instanceof InventoryScreen, 3000)) {
            throw new Blocked("the inventory did not open");
        }
        int selected = client(() -> mc.player.getInventory().selected);
        int menuSlot = client(() -> {
            AbstractContainerMenu menu = mc.player.containerMenu;
            for (int i = 0; i < menu.slots.size(); i++) {
                if (menu.slots.get(i).container instanceof Inventory && menu.slots.get(i).getContainerSlot() == slot) {
                    return i;
                }
            }
            return -1;
        });
        slotClick(menuSlot, selected, ClickType.SWAP, "hover " + id + " and press hotbar " + (selected + 1));
        escape();
    }

    private void requireContainer() {
        if (!client(() -> mc.screen instanceof AbstractContainerScreen<?>)) {
            throw new Blocked("no container screen is open (screen: " + run.screenName() + ")");
        }
    }

    // ------------------------------------------------------------------ what the player is shown

    List<TutorialClient.Highlight> blockHighlights() {
        return client(() -> TutorialClient.INSTANCE.highlights().stream().filter(h -> h.kind() == TutorialClient.Kind.BLOCK).toList());
    }
}
