package fr.thegostsniperfr.arffornia.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class TutorialConfig {
    public static ModConfigSpec.IntValue MAX_PLOTS;
    public static ModConfigSpec.IntValue WARM_PLOTS;
    public static ModConfigSpec.ConfigValue<List<? extends String>> BLOCKED_COMMANDS;
    public static ModConfigSpec.BooleanValue ROCKET_ISLAND;

    public static void register(ModConfigSpec.Builder builder) {
        builder.comment("Tutorials (spec 023): the plots of the tutorial dimension").push("tutorial");

        MAX_PLOTS = builder
                .comment("Live plots at most, one per session of up to party_max players. Raise it when the queue is often used.")
                .defineInRange("maxPlots", 6, 1, 64);

        WARM_PLOTS = builder
                .comment("Plots kept pasted and ready for arffornia:new_player, so the teleport is instant.")
                .defineInRange("warmPlots", 2, 0, 64);

        BLOCKED_COMMANDS = builder
                .comment("Commands refused inside the tutorial dimension (players below op level 2): teleports out of a plot.")
                .defineListAllowEmpty("blockedCommands", List.of("home", "back", "tpa", "tpahere", "tpaccept", "spawn", "warp", "rtp"),
                        () -> "", value -> value instanceof String s && !s.isBlank());

        ROCKET_ISLAND = builder
                .comment("Let players walk on the island of the tour's rocket with /rocket. Their items wait for them; turned off, visitors are sent home.")
                .define("rocketIslandVisits", false);

        builder.pop();
    }
}
