package fr.thegostsniperfr.arffornia.multiblock;

import net.minecraft.core.BlockPos;

/**
 * A block entity whose block stays itself when its structure forms, instead of becoming a {@link MultiblockPartBlock}:
 * a Create kinetic port has to stay a kinetic block for its shaft to keep turning. It remembers its master and takes the
 * structure apart when it is removed ({@link Multiblocks#partRemoved}).
 */
public interface FormsInPlace {
    void joinStructure(BlockPos master);

    void leaveStructure();

    boolean isInStructure();
}
