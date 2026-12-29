package fr.thegostsniperfr.arffornia.client.help;

import fr.thegostsniperfr.arffornia.client.guide.LessonScreen;
import fr.thegostsniperfr.arffornia.client.guide.MachineSheetScreen;
import fr.thegostsniperfr.arffornia.client.jei.JeiLookup;
import fr.thegostsniperfr.arffornia.client.keys.BeginnerKeysScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.FriendScreen;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialClient;
import fr.thegostsniperfr.arffornia.client.tutorial.TutorialGuide;
import fr.thegostsniperfr.arffornia.client.web.WebProgression;
import fr.thegostsniperfr.arffornia.help.NextStep.Show;
import fr.thegostsniperfr.arffornia.network.ServerboundTutorialRequestPacket.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Opens what an answer talks about: the recipe, the page, the goals or the way to a block. */
final class ShowMe {
    private ShowMe() {
    }

    static void open(Show show, String arg) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        switch (show) {
            case RECIPE -> recipe(arg);
            case GUIDE -> {
                if (!LessonScreen.open(arg) && !MachineSheetScreen.open(arg.replaceFirst("^multiblocks/", "").replaceFirst("\\.md$", ""), null)) {
                    TutorialGuide.open(arg);
                }
            }
            case GOALS -> {
                WebProgression.open();
                TutorialClient.INSTANCE.showGoal(arg);
            }
            case TUTORIAL -> TutorialClient.request(Request.BEGIN, arg);
            case PATHS -> TutorialClient.request(Request.PATHS, "");
            case PLACE -> {
                String[] at = arg.split(",");
                TutorialClient.INSTANCE.leadTo(new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])));
            }
            case WORLD -> {
                switch (arg) {
                    case HelpIndex.KEYS -> mc.setScreen(new BeginnerKeysScreen());
                    case HelpIndex.FRIEND -> mc.setScreen(new FriendScreen());
                    case HelpIndex.TEAM_CHAT -> mc.setScreen(new ChatScreen("/ftbteams msg "));
                    case HelpIndex.SOUND -> mc.setScreen(new SoundOptionsScreen(null, mc.options));
                    default -> TutorialClient.INSTANCE.pointAtStep();
                }
            }
        }
    }

    private static void recipe(String item) {
        JeiLookup.recipe(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).map(ItemStack::new).orElse(ItemStack.EMPTY));
    }
}
