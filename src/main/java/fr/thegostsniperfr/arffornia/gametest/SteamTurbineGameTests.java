package fr.thegostsniperfr.arffornia.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import fr.thegostsniperfr.arffornia.fluid.ModFluids;
import fr.thegostsniperfr.arffornia.machine.heliostat.SteamTurbineBlockEntity;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStat;
import fr.thegostsniperfr.arffornia.machine.stats.MachineStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Steam Turbine (spec 022, Heliostat Field) and the {@code machine_stats} data map that caps it: the turbine burns
 * {@code c:steam} into FE at no more than its rate, and data can lower a stat but never raise it above the code cap.
 */
@GameTestHolder(Arffornia.MODID)
@PrefixGameTestTemplate(false)
public final class SteamTurbineGameTests {
    private static final String PLATFORM = "platform";
    private static final BlockPos TURBINE = new BlockPos(2, 1, 2);

    private SteamTurbineGameTests() {
    }

    private static int maxFePerTick() {
        MachineStats stats = MachineStats.of(ModBlocks.STEAM_TURBINE.get());
        return (int) stats.get(MachineStat.TURBINE_STEAM_PER_TICK) * (int) stats.get(MachineStat.TURBINE_FE_PER_STEAM);
    }

    private static IFluidHandler fluidInput(GameTestHelper helper) {
        IFluidHandler handler = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(TURBINE), Direction.UP);
        helper.assertTrue(handler != null, "The turbine should expose a fluid input");
        return handler;
    }

    @GameTest(template = PLATFORM)
    public static void steamIsInTheCommonSteamTag(GameTestHelper helper) {
        helper.assertTrue(ModFluids.STEAM.get().defaultFluidState().is(ModFluids.STEAM_TAG), "arffornia:steam should be in c:steam");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void turbineAcceptsSteamAndRefusesWater(GameTestHelper helper) {
        helper.setBlock(TURBINE, ModBlocks.STEAM_TURBINE.get());
        IFluidHandler input = fluidInput(helper);

        int water = input.fill(new FluidStack(Fluids.WATER, 1_000), IFluidHandler.FluidAction.EXECUTE);
        int steam = input.fill(new FluidStack(ModFluids.STEAM.get(), 1_000), IFluidHandler.FluidAction.EXECUTE);

        helper.assertTrue(water == 0, "The turbine must refuse water, took " + water);
        helper.assertTrue(steam == 1_000, "The turbine should take steam, took " + steam);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void turbineMakesAtMostItsCappedFePerTick(GameTestHelper helper) {
        helper.setBlock(TURBINE, ModBlocks.STEAM_TURBINE.get());
        fluidInput(helper).fill(new FluidStack(ModFluids.STEAM.get(), SteamTurbineBlockEntity.STEAM_CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        SteamTurbineBlockEntity turbine = (SteamTurbineBlockEntity) helper.getBlockEntity(TURBINE);

        helper.runAfterDelay(10, () -> {
            int expected = maxFePerTick();
            helper.assertTrue(turbine.lastFePerTick() == expected, "With a full tank the turbine should make exactly its cap of " + expected
                    + " FE/t, made " + turbine.lastFePerTick());
            helper.assertTrue(turbine.energy().getEnergyStored() <= expected * 11, "The buffer grew faster than the cap: "
                    + turbine.energy().getEnergyStored());
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void turbineStopsWhenItRunsOutOfSteam(GameTestHelper helper) {
        helper.setBlock(TURBINE, ModBlocks.STEAM_TURBINE.get());
        fluidInput(helper).fill(new FluidStack(ModFluids.STEAM.get(), 50), IFluidHandler.FluidAction.EXECUTE);
        SteamTurbineBlockEntity turbine = (SteamTurbineBlockEntity) helper.getBlockEntity(TURBINE);
        int fePerSteam = (int) MachineStats.of(ModBlocks.STEAM_TURBINE.get()).get(MachineStat.TURBINE_FE_PER_STEAM);

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(turbine.steam().isEmpty(), "All the steam should be burnt");
            helper.assertTrue(turbine.energy().getEnergyStored() == 50 * fePerSteam, "50 mB should give " + 50 * fePerSteam
                    + " FE, got " + turbine.energy().getEnergyStored());
            helper.assertTrue(turbine.lastFePerTick() == 0, "An empty turbine makes nothing");
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void turbinePushesFeIntoItsNeighbour(GameTestHelper helper) {
        helper.setBlock(TURBINE, ModBlocks.STEAM_TURBINE.get());
        // Mekanism's energy cube exposes no sided FE capability when set without a placer; this battery takes FE on every face.
        helper.setBlock(TURBINE.east(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("integrateddynamics:energy_battery")));
        fluidInput(helper).fill(new FluidStack(ModFluids.STEAM.get(), 500), IFluidHandler.FluidAction.EXECUTE);

        helper.succeedWhen(() -> {
            IEnergyStorage battery = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, helper.absolutePos(TURBINE.east()), Direction.WEST);
            helper.assertTrue(battery != null && battery.getEnergyStored() > 0, "The battery next to the turbine should receive FE, got "
                    + (battery == null ? "no FE capability" : battery.getEnergyStored()));
        });
    }

    @GameTest(template = PLATFORM)
    public static void machineStatsShippedForTheTurbineAreLoaded(GameTestHelper helper) {
        MachineStats stats = ModBlocks.STEAM_TURBINE.get().builtInRegistryHolder().getData(MachineStats.TYPE);

        helper.assertTrue(stats != null && stats.values().containsKey(MachineStat.TURBINE_STEAM_PER_TICK),
                "data/arffornia/data_maps/block/machine_stats.json should give the turbine its numbers, got " + stats);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void machineStatsAcceptAValueAtItsCodeCap(GameTestHelper helper) {
        String json = "{\"turbine_steam_per_tick\": " + MachineStat.TURBINE_STEAM_PER_TICK.max() + "}";

        var result = MachineStats.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));

        helper.assertTrue(result.isSuccess(), "A stat at its code cap is allowed: " + result);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void machineStatsRejectAValuePastItsCodeCap(GameTestHelper helper) {
        for (MachineStat stat : MachineStat.values()) {
            String json = "{\"" + stat.getSerializedName() + "\": " + (stat.max() + 0.5) + "}";

            var result = MachineStats.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));

            helper.assertTrue(result.isError(), stat.getSerializedName() + " above its cap must be rejected");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void machineStatsRejectNegativeAndUnknownStats(GameTestHelper helper) {
        var negative = MachineStats.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"mirror_heat\": -1}"));
        var unknown = MachineStats.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"warp_speed\": 1}"));

        helper.assertTrue(negative.isError(), "A negative stat must be rejected");
        helper.assertTrue(unknown.isError(), "An unknown stat must be rejected");
        helper.succeed();
    }
}
