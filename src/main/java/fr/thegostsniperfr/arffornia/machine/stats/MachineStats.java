package fr.thegostsniperfr.arffornia.machine.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * The {@code arffornia:machine_stats} block data map ({@code data/<ns>/data_maps/block/machine_stats.json}): balance
 * numbers per machine block, so they change without a release. A value below 0 or above its {@link MachineStat#max()}
 * fails to decode, so the loader rejects the file instead of letting data lift a cap.
 */
@EventBusSubscriber(modid = Arffornia.MODID, bus = EventBusSubscriber.Bus.MOD)
public record MachineStats(Map<MachineStat, Double> values) {
    public static final MachineStats DEFAULTS = new MachineStats(Map.of());

    public static final Codec<MachineStats> CODEC = Codec.unboundedMap(MachineStat.CODEC, Codec.DOUBLE)
            .validate(MachineStats::withinCaps)
            .xmap(MachineStats::new, MachineStats::values);

    public static final DataMapType<Block, MachineStats> TYPE = DataMapType.builder(
            ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "machine_stats"), Registries.BLOCK, CODEC).build();

    public MachineStats {
        EnumMap<MachineStat, Double> copy = new EnumMap<>(MachineStat.class);
        copy.putAll(values);
        values = Map.copyOf(copy);
    }

    /** The stats of {@code block}, or the code defaults when no data map entry names it. */
    public static MachineStats of(Block block) {
        MachineStats stats = block.builtInRegistryHolder().getData(TYPE);
        return stats == null ? DEFAULTS : stats;
    }

    public double get(MachineStat stat) {
        return values.getOrDefault(stat, stat.defaultValue());
    }

    private static DataResult<Map<MachineStat, Double>> withinCaps(Map<MachineStat, Double> values) {
        for (Map.Entry<MachineStat, Double> entry : values.entrySet()) {
            double value = entry.getValue();
            if (!(value >= 0 && value <= entry.getKey().max())) {
                return DataResult.error(() -> entry.getKey().getSerializedName() + " = " + value + " is outside 0.." + entry.getKey().max()
                        + "; a data map may lower a machine stat, never raise it above its code cap");
            }
        }
        return DataResult.success(values);
    }

    @SubscribeEvent
    public static void onRegisterDataMaps(RegisterDataMapTypesEvent event) {
        event.register(TYPE);
    }
}
