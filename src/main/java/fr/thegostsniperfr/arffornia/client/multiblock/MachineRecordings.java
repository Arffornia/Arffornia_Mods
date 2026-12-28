package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.client.rocket.RocketShaderPacks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.WeakHashMap;

/** The last look of each machine of a renderer, written again until its next one is due ({@link MachineDetail}). */
final class MachineRecordings<T extends MultiblockMachineBlockEntity> {
    interface Drawing {
        void draw(PoseStack poseStack, MultiBufferSource buffers);
    }

    private record Recording(int ticks, long look, RecordedMesh mesh) {
    }

    private final Map<T, Recording> recordings = new WeakHashMap<>();

    /** A machine of a guide or a Ponder scene does not stand in the player's world: its position says nothing of its distance. */
    static boolean isInTheWorld(MultiblockMachineBlockEntity machine) {
        Level world = Minecraft.getInstance().level;
        return world != null && world == machine.getLevel() && world.getBlockEntity(machine.getBlockPos()) == machine;
    }

    /** A shader pack draws the same faces again from the sun, for the shadows. */
    static boolean canSkipHiddenFaces() {
        return !RocketShaderPacks.inUse();
    }

    static int redrawTicks(MultiblockMachineBlockEntity machine) {
        return isInTheWorld(machine)
                ? MachineDetail.redrawTicks(machine.bounds().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()))
                : MachineDetail.LIVE;
    }

    void draw(T machine, int ticks, PoseStack poseStack, MultiBufferSource buffers, Drawing drawing) {
        long look = MachineDetail.look(machine.getLevel().getGameTime(), machine.getBlockPos().hashCode(), ticks);
        Recording recording = recordings.get(machine);
        if (recording == null || recording.ticks() != ticks || recording.look() != look) {
            RecordedMesh mesh = new RecordedMesh();
            drawing.draw(new PoseStack(), mesh);
            recording = new Recording(ticks, look, mesh);
            recordings.put(machine, recording);
        }
        // beside a machine, the far side of a glass block shows through its near side
        boolean isFacingOnly = ticks > 1 && canSkipHiddenFaces();
        recording.mesh().replay(poseStack.last(), buffers, isFacingOnly);
    }

    void forget(T machine) {
        recordings.remove(machine);
    }
}
