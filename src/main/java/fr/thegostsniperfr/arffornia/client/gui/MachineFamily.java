package fr.thegostsniperfr.arffornia.client.gui;

import net.minecraft.resources.ResourceLocation;

/**
 * The material a machine family wears on its title plaque and glass gauge caps, and the wall behind its process
 * drawing (docs design/game-screens.md, family palette). The frame itself stays vanilla grey.
 *
 * @param band      block texture of the strip behind the title plaque
 * @param bandShade brightness of that strip, 0..1
 * @param wall      block texture of the process window's backdrop
 * @param wallShade brightness of the backdrop; dark enough for white step names
 * @param plate     rivets and gauge caps
 * @param field     the plaque's face
 * @param ink       the plaque's text, 4.5:1 or more on {@code field}
 */
public record MachineFamily(ResourceLocation band, float bandShade, ResourceLocation wall, float wallShade, int plate, int field, int ink) {
    public static final MachineFamily HEAT = new MachineFamily(VanillaGui.block("bricks"), 0.95F, VanillaGui.block("stone_bricks"), 0.42F,
            0xFF78787E, 0xFFDED6CA, 0xFF2D231F);
    public static final MachineFamily WORKSHOP = new MachineFamily(VanillaGui.block("spruce_planks"), 1F, VanillaGui.block("spruce_planks"), 0.42F,
            0xFF78787E, 0xFFE0D8CA, 0xFF2A2219);
    public static final MachineFamily ELECTRIC = new MachineFamily(VanillaGui.block("iron_block"), 0.86F, VanillaGui.block("polished_deepslate"), 0.62F,
            0xFFB86E50, 0xFFD6DBE0, 0xFF1F242B);
}
