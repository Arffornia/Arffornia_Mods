package fr.thegostsniperfr.arffornia.fluid;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Our fluids. Steam is a gas that only lives in tanks and pipes: it has no bucket and no block, so it is never placed.
 * It is in {@code c:steam} (spec 022 D11), so pack machines that take the tag accept it and ours accept theirs.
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

    private ModFluids() {
    }

    private static BaseFlowingFluid.Properties steamProperties() {
        return new BaseFlowingFluid.Properties(STEAM_TYPE, STEAM, FLOWING_STEAM);
    }

    public static void register(IEventBus eventBus) {
        FLUID_TYPES.register(eventBus);
        FLUIDS.register(eventBus);
    }
}
