package fr.thegostsniperfr.arffornia.rocket;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.IntStream;

/** What a team paints its rocket and its pennant with. The order is the one of the launch post's screen; a site saves the name. */
public enum TeamColour implements StringRepresentable {
    RED(0xD0302B),
    ORANGE(0xF07A18),
    YELLOW(0xF7CB2D),
    GREEN(0x2F8A3A),
    BLUE(0x2E6BD6),
    PURPLE(0x8E44B8),
    WHITE(0xF6F3EA),
    BLACK(0x2B2D35);

    public static final StringRepresentable.EnumCodec<TeamColour> CODEC = StringRepresentable.fromEnum(TeamColour::values);

    private static final int CREAM = 0xF3EAD4, DARK = 0x2A2C36;
    /** From this luminance up, dark reads better than cream. */
    private static final double PALE = 140;

    public final int rgb;
    /** The emblem, the borders and the stripes: whichever of cream and dark reads on the colour. */
    public final int ink;

    TeamColour(int rgb) {
        this.rgb = rgb;
        this.ink = 0.2126 * (rgb >> 16 & 0xFF) + 0.7152 * (rgb >> 8 & 0xFF) + 0.0722 * (rgb & 0xFF) > PALE ? DARK : CREAM;
    }

    public static Optional<TeamColour> byIndex(int index) {
        return index < 0 || index >= values().length ? Optional.empty() : Optional.of(values()[index]);
    }

    /** The colour a team starts with: its own turn in the list, or the next one that no team of {@code taken} wears. */
    public static TeamColour firstOf(long team, Collection<TeamColour> taken) {
        int turn = Math.floorMod(team, values().length);
        List<TeamColour> turns = Arrays.asList(values());
        return IntStream.range(0, turns.size()).mapToObj(i -> turns.get((turn + i) % turns.size())).filter(colour -> !taken.contains(colour))
                .findFirst().orElse(turns.get(turn));
    }

    public Component label() {
        return Component.translatable("gui.arffornia.team_colour." + getSerializedName());
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
