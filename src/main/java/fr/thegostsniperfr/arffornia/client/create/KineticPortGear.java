package fr.thegostsniperfr.arffornia.client.create;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.compat.create.CreateCompat;
import fr.thegostsniperfr.arffornia.compat.create.KineticInputPortBlockEntity;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The gear on the front of the kinetic input port, turning at the speed of its Create network and still without one.
 * Flywheel draws all of them in one instanced call; the renderer is Create's own fallback when Flywheel is off.
 */
public final class KineticPortGear {
    private static final PartialModel GEAR = PartialModel.of(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "block/kinetic_input_port_gear"));

    private KineticPortGear() {
    }

    /** Loads the class while mods are built: Flywheel only bakes the parts it knows before the models load. */
    public static void init() {
    }

    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        SimpleBlockEntityVisualizer.builder(CreateCompat.KINETIC_INPUT_PORT_BE.get())
                .factory((context, port, partialTick) -> new SingleAxisRotatingVisual<>(context, port, partialTick,
                        Direction.get(Direction.AxisDirection.POSITIVE, back(port).getAxis()), Models.partial(GEAR, back(port))))
                .skipVanillaRender(port -> true)
                .apply();
        event.registerBlockEntityRenderer(CreateCompat.KINETIC_INPUT_PORT_BE.get(), Renderer::new);
    }

    /** Create turns a part modelled to the south onto the side it is given; the gear is modelled to the north. */
    private static Direction back(KineticInputPortBlockEntity port) {
        return port.getBlockState().getValue(DirectionalKineticBlock.FACING).getOpposite();
    }

    private static final class Renderer extends KineticBlockEntityRenderer<KineticInputPortBlockEntity> {
        private Renderer(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected SuperByteBuffer getRotatedModel(KineticInputPortBlockEntity port, BlockState state) {
            return CachedBuffers.partialFacing(GEAR, state, back(port));
        }
    }
}
