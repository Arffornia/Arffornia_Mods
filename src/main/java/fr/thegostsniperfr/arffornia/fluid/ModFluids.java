package fr.thegostsniperfr.arffornia.fluid;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.item.ModItems;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Our fluids. Steam is a gas that only lives in tanks and pipes: it has no bucket and no block, so it is never placed.
 * It is in {@code c:steam} (spec 022 D11), so pack machines that take the tag accept it and ours accept theirs.
 * <p>
 * Wood tar (spec 028) is the Smelter's by-product of logs: thick and slow, it has a bucket and can be poured.
 */
public final class ModFluids {
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Arffornia.MODID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Arffornia.MODID);

    public static final TagKey<Fluid> STEAM_TAG = FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", "steam"));

    public static final DeferredHolder<FluidType, FluidType> STEAM_TYPE = FLUID_TYPES.register("steam", () -> new FluidType(
            FluidType.Properties.create().descriptionId("fluid_type.arffornia.steam")
                    .density(-1000).viscosity(200).temperature(373).lightLevel(0)
                    .canConvertToSource(false).canDrown(false).canSwim(false).canPushEntity(false).supportsBoating(false)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> STEAM = FLUIDS.register("steam",
            () -> new BaseFlowingFluid.Source(steamProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_STEAM = FLUIDS.register("flowing_steam",
            () -> new BaseFlowingFluid.Flowing(steamProperties()));

    public static final DeferredHolder<FluidType, FluidType> WOOD_TAR_TYPE = FLUID_TYPES.register("wood_tar", () -> new FluidType(
            FluidType.Properties.create().descriptionId("fluid_type.arffornia.wood_tar")
                    .density(1200).viscosity(6000).temperature(300).lightLevel(0)
                    .canConvertToSource(false).canSwim(false).canDrown(true).supportsBoating(false)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)));

    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> WOOD_TAR = FLUIDS.register("wood_tar",
            () -> new BaseFlowingFluid.Source(woodTarProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_WOOD_TAR = FLUIDS.register("flowing_wood_tar",
            () -> new BaseFlowingFluid.Flowing(woodTarProperties()));

    private ModFluids() {
    }

    private static BaseFlowingFluid.Properties woodTarProperties() {
        return new BaseFlowingFluid.Properties(WOOD_TAR_TYPE, WOOD_TAR, FLOWING_WOOD_TAR)
                .bucket(ModItems.WOOD_TAR_BUCKET).block(ModBlocks.WOOD_TAR)
                .slopeFindDistance(2).levelDecreasePerBlock(2).tickRate(30);
    }

    private static BaseFlowingFluid.Properties steamProperties() {
        return new BaseFlowingFluid.Properties(STEAM_TYPE, STEAM, FLOWING_STEAM);
    }

    public static void register(IEventBus eventBus) {
        FLUID_TYPES.register(eventBus);
        FLUIDS.register(eventBus);
    }
}
