package fr.thegostsniperfr.arffornia.mixin;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.GameModeCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;

@Mixin(GameModeCommand.class)
public interface GameModeCommandInvoker {
    /** Vanilla's switch, with its feedback to the source and to the operators. */
    @Invoker("setMode")
    static int arffornia$setMode(CommandContext<CommandSourceStack> source, Collection<ServerPlayer> players, GameType gameType) {
        throw new AssertionError();
    }
}
