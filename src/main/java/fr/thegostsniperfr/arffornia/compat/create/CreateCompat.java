package fr.thegostsniperfr.arffornia.compat.create;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.multiblock.FrontShape;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blocks that exist only with Create (spec 028): the kinetic input port. Only {@link Arffornia} calls {@link #register},
 * after checking Create is loaded, so no Create class loads without it. Data that names these blocks either carries a
 * {@code neoforge:mod_loaded} condition or reads the id leniently ({@code Substitute}, optional tag entries).
 */
public final class CreateCompat {
    public static final String MOD_ID = "create";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Arffornia.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Arffornia.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Arffornia.MODID);

    public static final DeferredBlock<KineticInputPortBlock> KINETIC_INPUT_PORT = BLOCKS.register("kinetic_input_port",
            () -> new KineticInputPortBlock(FrontShape.solid(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F)
                    .sound(SoundType.METAL).pushReaction(PushReaction.BLOCK))));
    public static final DeferredItem<BlockItem> KINETIC_INPUT_PORT_ITEM = ITEMS.registerSimpleBlockItem(KINETIC_INPUT_PORT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KineticInputPortBlockEntity>> KINETIC_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("kinetic_input_port", () -> BlockEntityType.Builder.of(KineticInputPortBlockEntity::new,
                    KINETIC_INPUT_PORT.get()).build(null));

    private CreateCompat() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
    }
}
