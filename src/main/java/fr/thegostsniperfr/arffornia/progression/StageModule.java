package fr.thegostsniperfr.arffornia.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.thegostsniperfr.arffornia.api.dto.ArfforniaApiDtos;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * The Noyau module of a progression's open stage, as the website describes it: what it takes and what arrived, and how
 * many of the stage's milestones are done against the share that opens the next stage.
 */
public record StageModule(int stage, int done, int total, double threshold, List<Part> parts) {
    /** Parts nobody can make before a goal unlocks a machine: the osmium clump of the Matrix Core only comes from the Purification Chamber. */
    private static final Map<String, String> MACHINE_OF_PART = Map.of("arffornia:matrix_core", "mekanism:purification_chamber");

    public record Part(String item, int count, int delivered) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("item").forGetter(Part::item),
                Codec.INT.fieldOf("count").forGetter(Part::count),
                Codec.INT.fieldOf("delivered").forGetter(Part::delivered)
        ).apply(instance, Part::new));
        static final StreamCodec<ByteBuf, Part> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Part::item,
                ByteBufCodecs.VAR_INT, Part::count,
                ByteBufCodecs.VAR_INT, Part::delivered,
                Part::new);

        public int missing() {
            return Math.max(0, count - delivered);
        }
    }

    public static final Codec<StageModule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("stage").forGetter(StageModule::stage),
            Codec.INT.fieldOf("done").forGetter(StageModule::done),
            Codec.INT.fieldOf("total").forGetter(StageModule::total),
            Codec.DOUBLE.fieldOf("threshold").forGetter(StageModule::threshold),
            Part.CODEC.listOf().fieldOf("parts").forGetter(StageModule::parts)
    ).apply(instance, StageModule::new));

    public static final StreamCodec<ByteBuf, StageModule> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StageModule::stage,
            ByteBufCodecs.VAR_INT, StageModule::done,
            ByteBufCodecs.VAR_INT, StageModule::total,
            ByteBufCodecs.DOUBLE, StageModule::threshold,
            Part.STREAM_CODEC.apply(ByteBufCodecs.list()), StageModule::parts,
            StageModule::new);

    public StageModule {
        parts = List.copyOf(parts);
    }

    /** The open stage's module, or null when the website did not describe that stage. */
    @Nullable
    public static StageModule current(ArfforniaApiDtos.ProgressionState state) {
        if (state.stages() == null) {
            return null;
        }
        return state.stages().stream().filter(stage -> stage.number() == Math.max(1, state.openStage())).findFirst()
                .map(stage -> new StageModule(stage.number(), stage.done(), stage.total(), stage.threshold(),
                        stage.module() == null ? List.of() : stage.module().stream().map(part -> new Part(part.item(), part.count(), part.delivered())).toList()))
                .orElse(null);
    }

    public Optional<Part> part(String item) {
        return parts.stream().filter(part -> part.item().equals(item)).findFirst();
    }

    /** The same module with items the website has not counted added to what it has. */
    public StageModule plus(ToIntFunction<String> uncounted) {
        return new StageModule(stage, done, total, threshold, parts.stream()
                .map(part -> new Part(part.item(), part.count(), Math.min(part.count(), part.delivered() + uncounted.applyAsInt(part.item())))).toList());
    }

    /** The goal the team has to finish before it can make a part this module still misses. */
    public Optional<String> goalBefore(ProgressionModel model, ProgressionSnapshot progression) {
        return parts.stream().filter(part -> part.missing() > 0).map(part -> MACHINE_OF_PART.get(part.item())).filter(Objects::nonNull)
                .flatMap(machine -> model.unlockerOf(machine).stream()).filter(goal -> !progression.isCompleted(goal)).findFirst();
    }

    /** The stage has its milestones: only the module keeps the next one closed. */
    public boolean isLastStep() {
        return milestonesMissing() == 0 && !isDelivered();
    }

    public boolean isDelivered() {
        return parts.stream().allMatch(part -> part.missing() == 0);
    }

    /** Milestones of the stage the website asks for before the next one opens; the tolerance is the website's. */
    public int milestonesNeeded() {
        return (int) Math.ceil((threshold - 1e-9) * total);
    }

    public int milestonesMissing() {
        return Math.max(0, milestonesNeeded() - done);
    }
}
