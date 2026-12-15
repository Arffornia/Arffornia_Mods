package fr.thegostsniperfr.arffornia.item;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

public class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(Arffornia.MODID);

    public static final DeferredItem<Item> WRENCH = ITEMS.register("wrench", WrenchItem::new);
    public static final DeferredItem<CrateKeyItem> CRATE_KEY = ITEMS.register("crate_key", CrateKeyItem::new);
    public static final DeferredItem<StationCompassItem> STATION_COMPASS = ITEMS.register("station_compass", StationCompassItem::new);
    public static final DeferredItem<Item> SLAG = ITEMS.registerSimpleItem("slag");

    /** Arffornia components (spec 017 Noyau draft), in stage order; each stage ends with its flagship. */
    public static final List<DeferredItem<Item>> COMPONENTS = new ArrayList<>();

    public static final DeferredItem<Item> DRIVE_CORE = component("drive_core", Rarity.COMMON);
    public static final DeferredItem<Item> OSMIUM_LATTICE = component("osmium_lattice", Rarity.COMMON);
    public static final DeferredItem<Item> CHARGED_LENS = component("charged_lens", Rarity.COMMON);
    public static final DeferredItem<Item> SEED_CORE = component("seed_core", Rarity.UNCOMMON);

    public static final DeferredItem<Item> POLYMER_PLATE = component("polymer_plate", Rarity.COMMON);
    public static final DeferredItem<Item> ENERGY_LATTICE = component("energy_lattice", Rarity.COMMON);
    public static final DeferredItem<Item> MACHINE_CORE_PACK = component("machine_core_pack", Rarity.COMMON);
    public static final DeferredItem<Item> GROWTH_MATRIX = component("growth_matrix", Rarity.COMMON);
    public static final DeferredItem<Item> RELAY_CORE = component("relay_core", Rarity.UNCOMMON);

    public static final DeferredItem<Item> PRESSURE_FRAME = component("pressure_frame", Rarity.COMMON);
    public static final DeferredItem<Item> LOGIC_MODULE = component("logic_module", Rarity.COMMON);
    public static final DeferredItem<Item> POWER_PACK = component("power_pack", Rarity.COMMON);
    public static final DeferredItem<Item> MOB_MATRIX = component("mob_matrix", Rarity.COMMON);
    public static final DeferredItem<Item> CONTROL_FRAME = component("control_frame", Rarity.COMMON);
    public static final DeferredItem<Item> LIVING_CORE = component("living_core", Rarity.COMMON);
    public static final DeferredItem<Item> MATRIX_CORE = component("matrix_core", Rarity.RARE);

    /** Spec 028: the first Arffornia materials (Smelter, Alloy Furnace) and parts (Assembler), in the order of the tech story. */
    public static final List<DeferredItem<Item>> MATERIALS = new ArrayList<>();

    public static final DeferredItem<BucketItem> WOOD_TAR_BUCKET = ITEMS.register("wood_tar_bucket",
            () -> new BucketItem(ModFluids.WOOD_TAR.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    public static final DeferredItem<Item> TARRED_PLANK = material("tarred_plank");
    public static final DeferredItem<Item> BUSHED_HUB = material("bushed_hub");
    public static final DeferredItem<Item> BLISTER_STEEL_INGOT = material("blister_steel_ingot");
    public static final DeferredItem<Item> STEEL_GEAR = material("steel_gear");
    public static final DeferredItem<Item> CRUCIBLE_STEEL_INGOT = material("crucible_steel_ingot");
    public static final DeferredItem<Item> GUNMETAL_INGOT = material("gunmetal_ingot");
    public static final DeferredItem<Item> WAXED_WIRE = material("waxed_wire");
    public static final DeferredItem<Item> THERMOPILE = material("thermopile");
    public static final DeferredItem<Item> CRUSHER_JAW = material("crusher_jaw");
    public static final DeferredItem<Item> GALENA_CRYSTAL = material("galena_crystal");
    public static final DeferredItem<Item> CRYSTAL_DETECTOR = material("crystal_detector");

    private static DeferredItem<Item> material(String id) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id);
        MATERIALS.add(item);
        return item;
    }

    private static DeferredItem<Item> component(String id, Rarity rarity) {
        DeferredItem<Item> item = ITEMS.registerSimpleItem(id, new Item.Properties().rarity(rarity));
        COMPONENTS.add(item);
        return item;
    }

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}