package fr.thegostsniperfr.arffornia.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public class CosmeticsConfig {
    public static ModConfigSpec.BooleanValue ENABLED;
    public static ModConfigSpec.IntValue REFRESH_SECONDS;

    public static void register(ModConfigSpec.Builder builder) {
        builder.comment("Hats and pets worn on the website, drawn in game (read by the server only)").push("cosmetics");

        ENABLED = builder
                .comment("Ask the website what each player wears and show it to the players around.")
                .define("cosmeticsEnabled", false);

        REFRESH_SECONDS = builder
                .comment("Seconds between two questions to the website about the same player: how long a change made on the website takes to show.")
                .defineInRange("cosmeticsRefreshSeconds", 60, 15, 3600);

        builder.pop();
    }
}
