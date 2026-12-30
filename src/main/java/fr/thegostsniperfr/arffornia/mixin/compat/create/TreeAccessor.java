package fr.thegostsniperfr.arffornia.mixin.compat.create;

import com.simibubi.create.content.kinetics.saw.TreeCutter;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(TreeCutter.Tree.class)
public interface TreeAccessor {
    @Accessor("logs")
    List<BlockPos> arffornia$logs();

    @Accessor("leaves")
    List<BlockPos> arffornia$leaves();

    @Accessor("attachments")
    List<BlockPos> arffornia$attachments();
}
