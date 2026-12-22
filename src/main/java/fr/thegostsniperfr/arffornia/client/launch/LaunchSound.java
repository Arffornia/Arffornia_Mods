package fr.thegostsniperfr.arffornia.client.launch;

import fr.thegostsniperfr.arffornia.Arffornia;
import fr.thegostsniperfr.arffornia.launch.LaunchLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The launch's low sound: as loud anywhere, on the ambient slider, heard from the side the launch is on. */
final class LaunchSound extends AbstractTickableSoundInstance {
    private static final double SIDE_DISTANCE = 12;
    @Nullable
    private final Vec3 direction;

    private LaunchSound(LaunchLook look, @Nullable Vec3 direction) {
        super(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Arffornia.MODID, "launch." + look.getSerializedName())),
                SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
        this.direction = direction;
        this.attenuation = Attenuation.NONE;
        this.relative = direction == null;
        this.volume = 0.8F;
        follow();
    }

    static void play(LaunchLook look, @Nullable Vec3 direction) {
        Minecraft.getInstance().getSoundManager().play(new LaunchSound(look, direction));
    }

    @Override
    public void tick() {
        follow();
    }

    private void follow() {
        if (direction != null) {
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            x = ear.x + direction.x * SIDE_DISTANCE;
            y = ear.y;
            z = ear.z + direction.z * SIDE_DISTANCE;
        }
    }
}
