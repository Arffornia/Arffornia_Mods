package fr.thegostsniperfr.arffornia.client.achievement;

import fr.thegostsniperfr.arffornia.client.help.Followed;
import fr.thegostsniperfr.arffornia.network.ClientboundAchievementToastPacket;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.Deque;

/** Shows achievement toasts one at a time, at least 4 s apart (spec 024), whatever arrives at once. */
public final class AchievementToasts {
    private static final long GAP_MS = 4000;
    private static final Deque<ClientboundAchievementToastPacket> QUEUE = new ArrayDeque<>();
    private static long nextAt;

    private AchievementToasts() {
    }

    public static void offer(ClientboundAchievementToastPacket packet) {
        if (packet.kind() == ClientboundAchievementToastPacket.Kind.QUEST) {
            Followed.questDone(packet.title());
        }
        QUEUE.addLast(packet);
        tick();
    }

    /** Whether one is on screen or waits for its turn. */
    public static boolean isBusy() {
        return !QUEUE.isEmpty() || Util.getMillis() < nextAt;
    }

    public static void tick() {
        long now = Util.getMillis();
        if (QUEUE.isEmpty() || now < nextAt) {
            return;
        }
        AchievementToast toast = new AchievementToast(QUEUE.removeFirst());
        Minecraft.getInstance().getToasts().addToast(toast);
        nextAt = now + Math.max(GAP_MS, toast.displayMs());
    }
}
