package fr.thegostsniperfr.arffornia.tutorial;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Where a tutorial runs (spec 023 Tutorial definition). {@code template} and {@code partyMax} only mean something for instanced ones. */
public record TutorialSpace(Type type, @Nullable ResourceLocation template, int partyMax) {
    public static final int DEFAULT_PARTY_MAX = 4;

    public enum Type {
        /** A private plot from a template, steps in order. */
        INSTANCED,
        /** The real world, steps in order. */
        WORLD,
        /** The real world, each step once, any order. */
        TIPS
    }

    public boolean isInstanced() {
        return type == Type.INSTANCED;
    }
}
