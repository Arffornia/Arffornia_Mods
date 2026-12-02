package fr.thegostsniperfr.arffornia.tutorial.gate;

import fr.thegostsniperfr.arffornia.block.entity.ModBlockEntities;
import fr.thegostsniperfr.arffornia.tutorial.PlotAllocator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The tutorial a gate starts; the base tutorial until an admin binds another with {@code /tutorial admin gate}. */
public final class TutorialGateBlockEntity extends BlockEntity {
    private ResourceLocation tutorial = PlotAllocator.WARM_TUTORIAL;

    public TutorialGateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TUTORIAL_GATE_BE.get(), pos, state);
    }

    public ResourceLocation tutorial() {
        return tutorial;
    }

    public void bind(ResourceLocation id) {
        tutorial = id;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("tutorial", tutorial.toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("tutorial"));
        if (id != null) {
            tutorial = id;
        }
    }
}
