package fr.thegostsniperfr.arffornia.compat.create;

import com.simibubi.create.content.kinetics.saw.TreeCutter;
import fr.thegostsniperfr.arffornia.compat.ftbchunks.MachineClaims;
import fr.thegostsniperfr.arffornia.mixin.compat.create.TreeAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;

import java.util.List;

/** The part of a felled tree that the claim rule for machines ({@link MachineClaims}) leaves to the saw. */
public final class SawnTree {
    private SawnTree() {
    }

    public static TreeCutter.Tree outsideClaims(TreeCutter.Tree tree, Level level, GlobalPos saw) {
        TreeAccessor parts = (TreeAccessor) tree;
        return new TreeCutter.Tree(outside(parts.arffornia$logs(), level, saw), outside(parts.arffornia$leaves(), level, saw),
                outside(parts.arffornia$attachments(), level, saw));
    }

    private static List<BlockPos> outside(List<BlockPos> blocks, Level level, GlobalPos saw) {
        return blocks.stream().filter(pos -> MachineClaims.mayReach(level, saw, pos)).toList();
    }
}
