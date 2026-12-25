package fr.thegostsniperfr.arffornia.client.scene;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.client.rocket.RocketSceneHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Lists the mod's sounds as the {@code rocket_sound} scene plays them, to line a recording up with the flight. */
@EventBusSubscriber(modid = Arffornia.MODID, value = Dist.CLIENT)
final class SceneSoundLog {
    private SceneSoundLog() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onSound(PlaySoundEvent event) throws IOException {
        SoundInstance sound = event.getSound();
        if (!"rocket_sound".equals(System.getProperty(SceneRun.PROPERTY)) || sound == null || !sound.getLocation().getNamespace().equals(Arffornia.MODID)) {
            return;
        }
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Files.writeString(Path.of(System.getProperty("arffornia.scene.out"), "played.txt"), String.format(Locale.ROOT, "%d %.2f %s %.0f%n", System.currentTimeMillis(),
                RocketSceneHooks.seconds(), sound.getLocation().getPath(), ear.distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ()))), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
