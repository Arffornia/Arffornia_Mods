package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * The rule-based shapes a definition may declare in its {@code shape} object, by {@code type}. Templates are not here:
 * they come from the {@code structure} field, which names an NBT file.
 */
public final class MultiblockShapes {
    public static final ResourceLocation CUBOID = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "cuboid");
    public static final ResourceLocation LINKED_UNITS = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "linked_units");
    public static final ResourceLocation LINE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "line");

    private static final Map<ResourceLocation, MapCodec<? extends MultiblockShape>> TYPES = Map.of(
            CUBOID, CuboidShape.CODEC, LINKED_UNITS, LinkedUnitsShape.CODEC, LINE, LineShape.CODEC);
    private static final Map<ResourceLocation, StreamCodec<RegistryFriendlyByteBuf, ? extends MultiblockShape>> STREAM_TYPES = Map.of(
            CUBOID, CuboidShape.STREAM_CODEC, LINKED_UNITS, LinkedUnitsShape.STREAM_CODEC, LINE, LineShape.STREAM_CODEC);

    public static final Codec<MultiblockShape> CODEC = ResourceLocation.CODEC
            .validate(type -> TYPES.containsKey(type) ? DataResult.success(type) : DataResult.error(() -> "unknown shape type " + type))
            .dispatch("type", MultiblockShapes::typeOf, TYPES::get);

    /** A rule-based shape for the client hologram, sent with its type. */
    public static final StreamCodec<RegistryFriendlyByteBuf, MultiblockShape> STREAM_CODEC = ResourceLocation.STREAM_CODEC
            .<RegistryFriendlyByteBuf>cast().dispatch(MultiblockShapes::typeOf, STREAM_TYPES::get);

    private MultiblockShapes() {
    }

    /** Whether {@code shape} is one of the rule-based shapes a definition can declare. */
    public static boolean isRuleBased(MultiblockShape shape) {
        return shape instanceof CuboidShape || shape instanceof LinkedUnitsShape || shape instanceof LineShape;
    }

    private static ResourceLocation typeOf(MultiblockShape shape) {
        if (shape instanceof CuboidShape) {
            return CUBOID;
        }
        if (shape instanceof LinkedUnitsShape) {
            return LINKED_UNITS;
        }
        if (shape instanceof LineShape) {
            return LINE;
        }
        throw new IllegalArgumentException("no data type for " + shape.getClass().getSimpleName());
    }
}
