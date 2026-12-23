package fr.thegostsniperfr.arffornia.client.star;

import fr.thegostsniperfr.arffornia.Arffornia;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Vector3f;

/** Spike: a finished star warms the night: open ground gets a low amber light, through the game's own light map. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class StarLight extends DimensionSpecialEffects.OverworldEffects {
    private static final Vector3f AMBER = new Vector3f(0.46F, 0.25F, 0.11F);

    @SubscribeEvent
    public static void onEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(BuiltinDimensionTypes.OVERWORLD_EFFECTS, new StarLight());
    }

    @Override
    public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float blockLightRedFlicker, float skyLight,
                                     int pixelX, int pixelY, Vector3f colors) {
        if (level.dimension() != Level.OVERWORLD) {
            return;
        }
        float amount = StarRenderer.nightLight() * (1 - Mth.clamp((skyDarken - 0.2F) / 0.6F, 0, 1)) * pixelY / 15F * (1 - 0.8F * level.getRainLevel(partialTicks));
        if (amount > 0) {
            colors.add(AMBER.x * amount, AMBER.y * amount, AMBER.z * amount);
            colors.set(Math.min(colors.x, 1), Math.min(colors.y, 1), Math.min(colors.z, 1));
        }
    }
}
