package fr.thegostsniperfr.arffornia.client.ponder;

import net.createmod.catnip.gui.ScreenOpener;
import net.createmod.ponder.foundation.PonderIndex;
import net.createmod.ponder.foundation.PonderScene;
import net.createmod.ponder.foundation.ui.PonderUI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The only way into Ponder's classes; {@link ArfforniaPonder} reaches it after checking that Ponder is loaded. */
final class PonderBridge {
    private PonderBridge() {
    }

    static void register() {
        PonderIndex.addPlugin(new ArfforniaPonderPlugin());
    }

    static boolean openScene(ResourceLocation sceneId) {
        ResourceLocation component = ArfforniaPonderPlugin.componentOf(sceneId);
        List<PonderScene> scenes = new ArrayList<>(PonderIndex.getSceneAccess().compile(component));
        int index = -1;
        for (int i = 0; i < scenes.size(); i++) {
            if (scenes.get(i).getId().equals(sceneId)) {
                index = i;
            }
        }
        if (index < 0) {
            return false;
        }
        Collections.rotate(scenes, -index);
        ScreenOpener.transitionTo(new PonderUI(scenes) {
        });
        return true;
    }

    /** Jumps the open Ponder screen to a scene time; false when no Ponder screen is open. */
    static boolean seek(net.minecraft.client.gui.screens.Screen screen, int ticks) {
        if (screen instanceof PonderUI ui) {
            ui.seekToTime(ticks);
            return true;
        }
        return false;
    }

    static boolean openFor(ItemStack stack) {
        if (!PonderIndex.getSceneAccess().doScenesExistForId(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            return false;
        }
        ScreenOpener.transitionTo(PonderUI.of(stack));
        return true;
    }
}
