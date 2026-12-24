package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.multiblock.BlockPlacement;
import fr.thegostsniperfr.arffornia.multiblock.PlanGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** The blocks of a plan in full daylight with nothing around them, so their models draw as they would in the world. */
final class PlanLevel implements BlockAndTintGetter {
    private static final int FULL = 15;

    private final PlanGrid blocks;

    PlanLevel(List<BlockPlacement> blocks) {
        this.blocks = new PlanGrid(blocks);
    }

    @Override
    public float getShade(Direction direction, boolean isShaded) {
        if (!isShaded) {
            return 1;
        }
        return switch (direction) {
            case UP -> 1;
            case DOWN -> 0.5F;
            case NORTH, SOUTH -> 0.8F;
            case EAST, WEST -> 0.6F;
        };
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return Objects.requireNonNull(Minecraft.getInstance().level).getLightEngine();
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return FULL;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkening) {
        return FULL - darkening;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return resolver.getColor(Objects.requireNonNull(Minecraft.getInstance().level).registryAccess().registryOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS),
                pos.getX(), pos.getZ());
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return blocks.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return blocks.getFluidState(pos);
    }

    @Override
    public int getHeight() {
        return blocks.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return blocks.getMinBuildHeight();
    }
}
