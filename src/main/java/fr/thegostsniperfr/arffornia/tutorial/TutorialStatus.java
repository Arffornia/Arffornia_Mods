package fr.thegostsniperfr.arffornia.tutorial;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum TutorialStatus implements StringRepresentable {
    NOT_STARTED,
    IN_PROGRESS,
    PAUSED,
    COMPLETED,
    SKIPPED;

    public static final Codec<TutorialStatus> CODEC = StringRepresentable.fromEnum(TutorialStatus::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
