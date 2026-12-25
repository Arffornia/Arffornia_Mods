package fr.thegostsniperfr.arffornia.achievement;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/** The effort an achievement level asks (spec 024): its frame, firework colours and score points. */
public enum Tier {
    BRONZE(0xD9804A, new int[] {0xB4592E, 0xF2B07A}, 1),
    SILVER(0xC9D0D8, new int[] {0xFFFFFF, 0xB9C0C8}, 3),
    GOLD(0xF2C14E, new int[] {0xF2C14E, 0xFFF2C4}, 10),
    DIAMOND(0x5FF0E0, new int[] {0x5FF0E0, 0x1AA39A, 0xE6FFFC}, 25);

    private final int colour;
    private final int[] firework;
    private final int points;

    Tier(int colour, int[] firework, int points) {
        this.colour = colour;
        this.firework = firework;
        this.points = points;
    }

    public int colour() {
        return colour;
    }

    public int[] fireworkColours() {
        return firework.clone();
    }

    /** Default points; the website's config is the record and sends its own in the catalogue. */
    public int points() {
        return points;
    }

    /** Gold and diamond play the longer chime and announce to the whole server (D4). */
    public boolean isHigh() {
        return this == GOLD || this == DIAMOND;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** "Bronze · 1 point", with the points of the website's catalogue. */
    public MutableComponent scoreLine(int cataloguePoints) {
        return Component.translatable(cataloguePoints == 1 ? "toast.arffornia.achievement.tier.one" : "toast.arffornia.achievement.tier",
                Component.translatable("achievement.arffornia.tier." + id()), cataloguePoints);
    }

    public static Tier of(String id) {
        return switch (id == null ? "" : id) {
            case "silver" -> SILVER;
            case "gold" -> GOLD;
            case "diamond" -> DIAMOND;
            default -> BRONZE;
        };
    }
}
