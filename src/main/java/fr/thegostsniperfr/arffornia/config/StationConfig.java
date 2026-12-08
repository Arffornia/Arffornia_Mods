package fr.thegostsniperfr.arffornia.config;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class StationConfig {
    public static ModConfigSpec.ConfigValue<String> ZONE;
    public static ModConfigSpec.IntValue WARMUP_SECONDS;
    public static ModConfigSpec.IntValue COOLDOWN_SECONDS;
    public static ModConfigSpec.ConfigValue<List<? extends String>> STARTER_KIT;

    public static void register(ModConfigSpec.Builder builder) {
        builder.comment("The station hub: /station, the Station Compass and the first-join kit").push("station");

        ZONE = builder
                .comment("The placed zone /station and the Station Compass lead to (recorded by /arffornia zone place <zone> <pos> setspawn).")
                .define("zone", "arffornia:station", value -> value instanceof String s && ResourceLocation.tryParse(s) != null);

        WARMUP_SECONDS = builder
                .comment("Seconds a player stands still before /station teleports them; moving or taking damage cancels it.")
                .defineInRange("warmupSeconds", 3, 0, 30);

        COOLDOWN_SECONDS = builder
                .comment("Seconds between two /station teleports of a player.")
                .defineInRange("cooldownSeconds", 60, 0, 3600);

        STARTER_KIT = builder
                .comment("Items given once on a player's first join, besides the Station Compass: \"<item id> <count>\".")
                .defineListAllowEmpty("starterKit", List.of("minecraft:cooked_beef 16"), () -> "minecraft:bread 1",
                        value -> value instanceof String s && s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+ [0-9]{1,2}"));

        builder.pop();
    }

    public static ResourceLocation zone() {
        return ResourceLocation.parse(ZONE.get());
    }
}
