package fr.thegostsniperfr.arffornia.machine;

import java.util.Locale;

/** What a redstone signal on a machine's controller does: nothing, or it must be on, or off, for the machine to work. */
public enum RedstoneMode {
    IGNORED, ACTIVE_WITH_SIGNAL, ACTIVE_WITHOUT_SIGNAL;

    public boolean allows(boolean powered) {
        return switch (this) {
            case IGNORED -> true;
            case ACTIVE_WITH_SIGNAL -> powered;
            case ACTIVE_WITHOUT_SIGNAL -> !powered;
        };
    }

    public RedstoneMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public String translationKey() {
        return "gui.arffornia.machine.redstone." + name().toLowerCase(Locale.ROOT);
    }

    public static RedstoneMode byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : IGNORED;
    }
}
