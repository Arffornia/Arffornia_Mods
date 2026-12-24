package fr.thegostsniperfr.arffornia.compat.mekanism;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.machine.SideMode;
import fr.thegostsniperfr.arffornia.multiblock.FrontShape;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockPartBlockEntity;
import fr.thegostsniperfr.arffornia.multiblock.PortKind;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Blocks that exist only with Mekanism (spec 035): the gas ports, on its chemical capability, which the pack's other pipe and
 * storage mods share. Only {@link Arffornia} calls {@link #register}, after checking Mekanism is loaded, so no Mekanism class
 * loads without it. Data names these blocks as it does Create's ({@code CreateCompat}).
 */
public final class MekanismCompat {
    public static final String MOD_ID = "mekanism";
    public static final long GAS_CAPACITY = 4_000;

    private static final ResourceLocation CHEMICAL_HANDLER = ResourceLocation.fromNamespaceAndPath(MOD_ID, "chemical_handler");
    public static final BlockCapability<IChemicalHandler, @Nullable Direction> CHEMICAL_BLOCK = BlockCapability.createSided(CHEMICAL_HANDLER, IChemicalHandler.class);
    public static final ItemCapability<IChemicalHandler, @Nullable Void> CHEMICAL_ITEM = ItemCapability.createVoid(CHEMICAL_HANDLER, IChemicalHandler.class);

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Arffornia.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Arffornia.MODID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Arffornia.MODID);

    public static final DeferredBlock<GasPortBlock> GAS_INPUT_PORT = port("gas_input_port", PortKind.GAS_INPUT);
    public static final DeferredBlock<GasPortBlock> GAS_OUTPUT_PORT = port("gas_output_port", PortKind.GAS_OUTPUT);

    /**
     * The one gas tank of a formed machine: its input ports fill it, its output ports drain it, since no recipe uses gas
     * yet. An attachment of the master block, so that the machine itself never names a Mekanism class. The tank takes
     * any chemical but a radioactive one, which Mekanism's default validator refuses.
     */
    static final Supplier<AttachmentType<IChemicalTank>> GAS_TANK = ATTACHMENTS.register("gas_tank",
            () -> AttachmentType.serializable(MekanismCompat::newTank).build());

    private MekanismCompat() {
    }

    private static IChemicalTank newTank(IAttachmentHolder machine) {
        return BasicChemicalTank.create(GAS_CAPACITY, ((BlockEntity) machine)::setChanged);
    }

    private static DeferredBlock<GasPortBlock> port(String id, PortKind kind) {
        DeferredBlock<GasPortBlock> port = BLOCKS.register(id, () -> new GasPortBlock(kind, FrontShape.solid(BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL))));
        ITEMS.registerSimpleBlockItem(port);
        return port;
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(MekanismCompat::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(CHEMICAL_BLOCK, (level, pos, state, be, side) -> be instanceof MultiblockPartBlockEntity part ? gas(part, side) : null,
                ModBlocks.MULTIBLOCK_PART.get());
    }

    @Nullable
    private static IChemicalHandler gas(MultiblockPartBlockEntity part, @Nullable Direction face) {
        SideMode mode = part.side(face);
        return part.port().filter(PortKind::carriesGas).isPresent() && mode != SideMode.NONE ? new PortGasHandler(part, mode) : null;
    }
}
