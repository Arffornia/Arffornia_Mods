package fr.thegostsniperfr.arffornia.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The OpenAL source behind a playing sound, for what the game has no setting for. */
@Mixin(Channel.class)
public interface ChannelAccessor {
    @Accessor("source")
    int arffornia$source();
}
