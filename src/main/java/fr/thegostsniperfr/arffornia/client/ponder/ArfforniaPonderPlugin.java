package fr.thegostsniperfr.arffornia.client.ponder;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.block.ModBlocks;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/** Registers the Arffornia scenes on the items a player holds [W] over. Scene text lives in the lang files. */
final class ArfforniaPonderPlugin implements PonderPlugin {
    private static final Map<ResourceLocation, ResourceLocation> COMPONENT_OF_SCENE = Map.of(
            ArfforniaPonder.SPACE_ELEVATOR, ModBlocks.SPACE_ELEVATOR.getId(),
            ArfforniaPonder.STAGE_BAND, ModBlocks.SPACE_ELEVATOR.getId(),
            ArfforniaPonder.SMELTER, ModBlocks.SMELTER_CONTROLLER.getId(),
            ArfforniaPonder.ASSEMBLER, ModBlocks.ASSEMBLER_CONTROLLER.getId());

    static ResourceLocation componentOf(ResourceLocation sceneId) {
        return COMPONENT_OF_SCENE.get(sceneId);
    }

    @Override
    public String getModId() {
        return Arffornia.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(ModBlocks.SPACE_ELEVATOR.getId())
                .addStoryBoard("space_elevator", ArfforniaScenes::spaceElevator)
                .addStoryBoard("stage_band", ArfforniaScenes::stageBand);
        helper.forComponents(ModBlocks.SMELTER_CONTROLLER.getId(), ModBlocks.MACHINE_CASING.getId(), ModBlocks.ITEM_INPUT_PORT.getId(),
                        ModBlocks.ITEM_OUTPUT_PORT.getId(), ModBlocks.ENERGY_INPUT_PORT.getId())
                .addStoryBoard("smelter", ArfforniaScenes::smelter);
        helper.forComponents(ModBlocks.ASSEMBLER_CONTROLLER.getId(), ModBlocks.FIREBOX.getId(), ModBlocks.FLUID_INPUT_PORT.getId())
                .addStoryBoard("assembler", ArfforniaScenes::assembler);
    }
}
