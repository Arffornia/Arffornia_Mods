package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Players whose body is not drawn because they watch a tutorial cinematic: the local player while the camera is away
 * from them, and the others for as long as the server said. Body, name tag and effect particles all go; no potion
 * effect is involved, so nothing else (armour, held items, swirls) can give the body away.
 */
public final class CinematicBodies {
    private static final Map<UUID, Long> HIDDEN_UNTIL = new ConcurrentHashMap<>();

    private CinematicBodies() {
    }

    static void hide(UUID player, float seconds) {
        if (seconds <= 0) {
            HIDDEN_UNTIL.remove(player);
        } else {
            HIDDEN_UNTIL.put(player, Util.getMillis() + (long) (seconds * 1000));
        }
    }

    public static boolean hidden(Entity entity) {
        if (TutorialCamera.active() && entity == Minecraft.getInstance().player) {
            return true;
        }
        Long until = HIDDEN_UNTIL.get(entity.getUUID());
        if (until == null) {
            return false;
        }
        if (Util.getMillis() > until) {
            HIDDEN_UNTIL.remove(entity.getUUID());
            return false;
        }
        return true;
    }

    static void reset() {
        HIDDEN_UNTIL.clear();
    }
}
