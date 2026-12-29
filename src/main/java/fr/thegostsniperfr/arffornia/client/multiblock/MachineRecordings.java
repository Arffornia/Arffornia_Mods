package fr.thegostsniperfr.arffornia.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.thegostsniperfr.arffornia.client.rocket.RocketShaderPacks;
import fr.thegostsniperfr.arffornia.multiblock.MultiblockMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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

    /**
     * Not with a shader pack, which draws the same faces again from the sun for the shadows, nor from under the machine:
     * the models have no faces on the ground, so the inside shows.
     */
    static boolean canSkipHiddenFaces(MultiblockMachineBlockEntity machine) {
        return !RocketShaderPacks.inUse() && camera().y >= machine.bounds().minY;
    }

    private static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    static int redrawTicks(MultiblockMachineBlockEntity machine) {
        return isInTheWorld(machine)
                ? MachineDetail.redrawTicks(machine.bounds().distanceToSqr(camera()))
                : MachineDetail.LIVE;
    }

    void draw(T machine, int ticks, PoseStack poseStack, MultiBufferSource buffers, Drawing drawing) {
        long look = MachineDetail.look(machine.getLevel().getGameTime(), machine.getBlockPos().hashCode(), ticks);
        Recording recording = recordings.get(machine);
        if (recording == null || recording.ticks() != ticks || recording.look() != look) {
            RecordedMesh mesh = recording == null ? new RecordedMesh() : recording.mesh();
            mesh.clear();
            drawing.draw(new PoseStack(), mesh);
            recording = new Recording(ticks, look, mesh);
            recordings.put(machine, recording);
        }
        // beside a machine, the far side of a glass block shows through its near side
        boolean isFacingOnly = ticks > 1 && canSkipHiddenFaces(machine);
        recording.mesh().replay(poseStack.last(), buffers, isFacingOnly);
    }

    void forget(T machine) {
        recordings.remove(machine);
    }
}
