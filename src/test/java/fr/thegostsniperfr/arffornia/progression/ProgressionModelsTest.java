package fr.thegostsniperfr.arffornia.progression;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressionModelsTest {
    private static ProgressionModel saved(int format) {
        ProgressionModel model = new ProgressionModel(7, "etag-7", Map.of("a", new ProgressionModel.Rule(1, List.of(), Map.of("en", "A"), "", Map.of(), List.of())));
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", format);
        tag.put("model", ProgressionModel.CODEC.encodeStart(NbtOps.INSTANCE, model).getOrThrow());
        return ProgressionModels.load(tag, RegistryAccess.EMPTY).model();
    }

    @Test
    void readsACopyWithoutTheUnlocksOfItsGoalsAgainWhole() {
        ProgressionModel fromBeforeUnlocks = saved(3);

        assertEquals("", fromBeforeUnlocks.etag());
        assertEquals(7, fromBeforeUnlocks.version());
    }

    @Test
    void keepsTheEtagOfACopyThatHoldsEverything() {
        assertEquals("etag-7", saved(ProgressionModels.FORMAT).etag());
    }
}
