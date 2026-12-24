package fr.thegostsniperfr.arffornia.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Other blocks a fixed structure accepts where its pattern has {@code block} (spec 028: a firebox where an Alloy Furnace kiln
 * has its energy port, a kinetic input port in the Smelter's firebox hatch, a fluid output port in place of one brick of
 * the Smelter's middle layer). In a definition file:
 * <pre>{@code {"block": "minecraft:bricks", "with": ["arffornia:fluid_output_port"], "layer": 1, "max": 1}}</pre>
 *
 * @param block the block of the pattern that may be replaced
 * @param with  the blocks accepted in its place
 * @param layer the pattern layer (0 is the bottom) where the replacement is allowed; empty means any layer
 * @param max   how many replacements of this rule one structure may hold; empty means no limit
 */
public record Substitute(Block block, List<Block> with, Optional<Integer> layer, Optional<Integer> max) {
    public static final int MAX_PER_STRUCTURE = 16;

    /**
     * Blocks registered only with an optional mod. Missing ones are dropped, as are ids of a mod that is not loaded; any
     * other unknown id is a typo and fails. Without Create a structure stays buildable with its other drives.
     */
    private static final Set<ResourceLocation> OPTIONAL_BLOCKS = Set.of(
            ResourceLocation.fromNamespaceAndPath("arffornia", "kinetic_input_port"),
            ResourceLocation.fromNamespaceAndPath("arffornia", "gas_input_port"),
            ResourceLocation.fromNamespaceAndPath("arffornia", "gas_output_port"));

    private static final Codec<List<Block>> PRESENT_BLOCKS = ResourceLocation.CODEC.listOf(1, 8).comapFlatMap(
            Substitute::presentBlocks, blocks -> blocks.stream().map(BuiltInRegistries.BLOCK::getKey).toList());

    private static DataResult<List<Block>> presentBlocks(List<ResourceLocation> ids) {
        List<Block> blocks = new ArrayList<>();
        for (ResourceLocation id : ids) {
            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);
            if (block.isPresent()) {
                blocks.add(block.get());
            } else if (!OPTIONAL_BLOCKS.contains(id) && ModList.get().isLoaded(id.getNamespace())) {
                return DataResult.error(() -> "Unknown block " + id);
            }
        }
        return DataResult.success(List.copyOf(blocks));
    }

    public static final Codec<Substitute> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("block").forGetter(Substitute::block),
            PRESENT_BLOCKS.fieldOf("with").forGetter(Substitute::with),
            Codec.intRange(0, 64).optionalFieldOf("layer").forGetter(Substitute::layer),
            Codec.intRange(1, 64).optionalFieldOf("max").forGetter(Substitute::max)
    ).apply(instance, Substitute::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, Substitute> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.BLOCK), Substitute::block,
            ByteBufCodecs.registry(Registries.BLOCK).apply(ByteBufCodecs.list(8)), Substitute::with,
            ByteBufCodecs.optional(ByteBufCodecs.VAR_INT), Substitute::layer,
            ByteBufCodecs.optional(ByteBufCodecs.VAR_INT), Substitute::max,
            Substitute::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, List<Substitute>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PER_STRUCTURE));

    /** The JSON form of a structure's substitutes, capped like the packet so a loaded definition always reaches clients. */
    public static final Codec<List<Substitute>> LIST_CODEC = CODEC.listOf(0, MAX_PER_STRUCTURE);

    public Substitute {
        with = List.copyOf(with);
    }

    /** Whether {@code found} may stand where the pattern has {@code expected}, at pattern layer {@code y}. */
    boolean accepts(Block expected, Block found, int y) {
        return block == expected && with.contains(found) && layer.map(only -> only == y).orElse(true);
    }

    int limit() {
        return max.orElse(Integer.MAX_VALUE);
    }
}
