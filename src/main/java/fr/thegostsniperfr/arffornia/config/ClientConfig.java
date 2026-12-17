package fr.thegostsniperfr.arffornia.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code arffornia-client.toml}: player-side choices, never synced from the server. */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue WEB_FPS;
    public static final ModConfigSpec.EnumValue<HudCorner> TARGET_HUD_CORNER;
    public static final ModConfigSpec.IntValue TARGET_HUD_OFFSET_X;
    public static final ModConfigSpec.IntValue TARGET_HUD_OFFSET_Y;
    public static final ModConfigSpec.BooleanValue TUTORIAL_COMPACT;
    public static final ModConfigSpec.DoubleValue MACHINE_OPENING_SECONDS;
    public static final ModConfigSpec.DoubleValue MACHINE_REOPENING_SECONDS;
    public static final ModConfigSpec.EnumValue<MachineMotion> MACHINE_MOTION;
    public static final ModConfigSpec.BooleanValue MACHINE_AUTO_STATIC;

    /** How much an open-machine screen moves: everything, only state changes (no opening), or a still picture. */
    public enum MachineMotion {
        FULL, REDUCED, STATIC
    }

    public enum HudCorner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("progression");
        WEB_FPS = builder
                .comment("Frame rate of the embedded page while the screen is open; it drops to 1 when closed.")
                .defineInRange("webFps", 30, 1, 60);
        builder.pop();
        builder.push("hud");
        TARGET_HUD_CORNER = builder
                .comment("Screen corner of the target milestone label. Move it if it collides with a minimap.")
                .defineEnum("targetCorner", HudCorner.BOTTOM_RIGHT);
        TARGET_HUD_OFFSET_X = builder
                .comment("Horizontal distance from that corner, in GUI pixels.")
                .defineInRange("targetOffsetX", 5, 0, 2000);
        TARGET_HUD_OFFSET_Y = builder
                .comment("Vertical distance from that corner, in GUI pixels.")
                .defineInRange("targetOffsetY", 5, 0, 2000);
        TUTORIAL_COMPACT = builder
                .comment("Tutorial tracker on one line (the tutorial hint key switches it in game).")
                .define("tutorialCompact", false);
        builder.pop();
        builder.push("machineScreen");
        MACHINE_OPENING_SECONDS = builder
                .comment("How long a machine takes to open the first time you open one in a session. Any key or click skips it.")
                .defineInRange("openingSeconds", 0.6, 0.0, 2.0);
        MACHINE_REOPENING_SECONDS = builder
                .comment("How long it takes to open again later in the same session.")
                .defineInRange("reopeningSeconds", 0.3, 0.0, 2.0);
        MACHINE_MOTION = builder
                .comment("FULL: opening and live machine. REDUCED: no opening, the machine still shows its state. STATIC: a still picture.")
                .defineEnum("motion", MachineMotion.FULL);
        MACHINE_AUTO_STATIC = builder
                .comment("Switch to a still picture by itself when frames take longer than 50 ms for 3 seconds.")
                .define("autoStatic", true);
        builder.pop();
        SPEC = builder.build();
    }

    private ClientConfig() {
    }
}
