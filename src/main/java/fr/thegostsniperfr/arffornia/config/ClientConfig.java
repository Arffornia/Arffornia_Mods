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
    public static final ModConfigSpec.BooleanValue KEY_ALERT;
    public static final ModConfigSpec.EnumValue<MachineMotion> MACHINE_MOTION;
    public static final ModConfigSpec.BooleanValue MACHINE_AUTO_STATIC;
    public static final ModConfigSpec.EnumValue<RocketQualityChoice> ROCKET_QUALITY;
    public static final ModConfigSpec.BooleanValue OTHERS_COSMETICS;
    public static final ModConfigSpec.EnumValue<TitlePlace> TITLE_PLACE;
    public static final ModConfigSpec.BooleanValue TITLE_SLIDESHOW;
    public static final ModConfigSpec.LongValue TITLE_NEWS_SEEN;

    /** The places behind the title screen, in the order of its slideshow. */
    public enum TitlePlace {
        LINE, BEEHIVE, MILL, CAVE
    }

    /** How much an open-machine screen moves: everything, only state changes (no arrival), or a still picture. */
    public enum MachineMotion {
        FULL, REDUCED, STATIC
    }

    /** How much smoke and detail the rocket show draws; AUTO follows the video settings and steps down when a flight is slow. */
    public enum RocketQualityChoice {
        AUTO, SMALL, MEDIUM, FULL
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
        KEY_ALERT = builder
                .comment("Says on join which keys the tutorial needs are not set.")
                .define("keyAlert", true);
        builder.pop();
        builder.push("machineScreen");
        MACHINE_MOTION = builder
                .comment("FULL: arrival (the view flies from the block in the world to the screen while the kiln flares up, under 0.9 s, any key or click skips it) and live machine. REDUCED: no arrival, the machine still shows its state. STATIC: a still picture.")
                .defineEnum("motion", MachineMotion.FULL);
        MACHINE_AUTO_STATIC = builder
                .comment("Switch to a still picture by itself when frames take longer than 50 ms for 3 seconds.")
                .define("autoStatic", true);
        builder.pop();
        builder.push("title");
        TITLE_PLACE = builder
                .comment("The place behind the title screen when the game starts (the title screen's own switch sets it).")
                .defineEnum("place", TitlePlace.LINE);
        TITLE_SLIDESHOW = builder
                .comment("The four places take turns, 20 s each. Minecraft's panorama speed at 0 stops every movement of the title screen.")
                .define("slideshow", true);
        TITLE_NEWS_SEEN = builder
                .comment("Id of the last news opened from the title screen: only a later one is marked as new.")
                .defineInRange("newsSeen", 0L, 0L, Long.MAX_VALUE);
        builder.pop();
        builder.push("rocket");
        ROCKET_QUALITY = builder
                .comment("Smoke and detail of the rocket launches. AUTO follows the video settings and steps down when a launch is slow; /arffornia bench rocket measures which level suits this computer.")
                .defineEnum("quality", RocketQualityChoice.AUTO);
        builder.pop();
        builder.push("othersLook");
        OTHERS_COSMETICS = builder
                .comment("Draw the hats and pets of the other players. Yours always show.")
                .define("othersCosmetics", true);
        builder.pop();
        SPEC = builder.build();
    }

    private ClientConfig() {
    }
}
