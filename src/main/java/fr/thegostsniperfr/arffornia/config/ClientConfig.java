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
    public static final ModConfigSpec.EnumValue<MachineEntry> MACHINE_ENTRY;
    public static final ModConfigSpec.EnumValue<MachineMotion> MACHINE_MOTION;
    public static final ModConfigSpec.BooleanValue MACHINE_AUTO_STATIC;

    /** How an open-machine screen arrives, once per open: see {@code client/screen/smelter/EntryTimeline}. */
    public enum MachineEntry {
        FLY_IN, IGNITION, ASSEMBLY
    }

    /** How much an open-machine screen moves: everything, only state changes (no arrival), or a still picture. */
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
        MACHINE_ENTRY = builder
                .comment("How the machine arrives when you open its screen (under 0.8 s, any key or click skips it). FLY_IN: the view dives from the block in the world. IGNITION: the kiln lights up. ASSEMBLY: the panels slide in around the turning machine.")
                .defineEnum("entry", MachineEntry.FLY_IN);
        MACHINE_MOTION = builder
                .comment("FULL: arrival and live machine. REDUCED: no arrival, the machine still shows its state. STATIC: a still picture.")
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
