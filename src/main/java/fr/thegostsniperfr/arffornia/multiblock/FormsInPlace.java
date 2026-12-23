package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * A block entity whose block stays itself when its structure forms, instead of becoming a {@link MultiblockPartBlock}:
 * a Create kinetic port has to stay a kinetic block for its shaft to keep turning. It remembers its master and takes the
 * structure apart when it is removed ({@link Multiblocks#partRemoved}).
 */
public interface FormsInPlace {
    void joinStructure(BlockPos master);

    void leaveStructure();

    /** The master it remembers, or null when it stands alone. A block moved with its data may remember one that no longer holds it. */
    @Nullable
    BlockPos structure();
}
