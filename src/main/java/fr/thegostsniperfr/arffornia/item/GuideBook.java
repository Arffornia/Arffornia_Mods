package fr.thegostsniperfr.arffornia.item;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** The Arffornia Guide as an item: GuideME's generic guide item set to our guide. Empty without GuideME. */
public final class GuideBook {
    public static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "guide");
    private static final ResourceLocation ITEM = ResourceLocation.fromNamespaceAndPath("guideme", "guide");
    private static final ResourceLocation GUIDE_ID = ResourceLocation.fromNamespaceAndPath("guideme", "guide_id");

    private GuideBook() {
    }

    @SuppressWarnings("unchecked")
    public static Optional<ItemStack> stack() {
        return BuiltInRegistries.ITEM.getOptional(ITEM).flatMap(item -> BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(GUIDE_ID).map(type -> {
            ItemStack stack = new ItemStack(item);
            stack.set((DataComponentType<ResourceLocation>) type, GUIDE);
            return stack;
        }));
    }
}
