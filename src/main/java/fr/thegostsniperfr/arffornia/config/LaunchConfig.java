package fr.thegostsniperfr.arffornia.config;

import fr.thegostsniperfr.arffornia.launch.LaunchLook;
import net.neoforged.neoforge.common.ModConfigSpec;

/** The live launch of spec 033: a team's progress seen in the sky by everyone online. */
public final class LaunchConfig {
    public enum Trigger { MILESTONE, STAGE }

    public static ModConfigSpec.BooleanValue ENABLED;
    public static ModConfigSpec.EnumValue<Trigger> TRIGGER;
    public static ModConfigSpec.EnumValue<LaunchLook> LOOK;
    public static ModConfigSpec.IntValue COUNTDOWN_SECONDS;
    public static ModConfigSpec.IntValue SPACING_SECONDS;

    private LaunchConfig() {
    }

    public static void register(ModConfigSpec.Builder builder) {
        builder.comment("The live launch: a team's progress seen in the sky by everyone online").push("liveLaunch");

        ENABLED = builder
                .comment("Off until the look is chosen. Progress made while it is off never launches later.")
                .define("enabled", false);

        TRIGGER = builder
                .comment("What a team launches for: every completed milestone, or only the stages it opens.")
                .defineEnum("trigger", Trigger.MILESTONE);

        LOOK = builder
                .comment("How the launch looks in the sky.")
                .defineEnum("look", LaunchLook.CAPSULE);

        COUNTDOWN_SECONDS = builder
                .comment("Seconds between the chat line and the launch.")
                .defineInRange("countdownSeconds", 30, 0, 300);

        SPACING_SECONDS = builder
                .comment("Least seconds between two launches; the teams that wait meanwhile launch together.")
                .defineInRange("spacingSeconds", 300, 0, 3600);

        builder.pop();
    }
}
