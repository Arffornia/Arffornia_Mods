package fr.thegostsniperfr.arffornia.client.help;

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
                if (!MachineSheetScreen.open(arg.replaceFirst("^multiblocks/", "").replaceFirst("\\.md$", ""), null)) {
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
                if (HelpIndex.KEYS.equals(arg)) {
                    mc.setScreen(new BeginnerKeysScreen());
                } else if (HelpIndex.FRIEND.equals(arg)) {
                    mc.setScreen(new FriendScreen());
                }
            }
        }
    }

    private static void recipe(String item) {
        JeiLookup.recipe(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).map(ItemStack::new).orElse(ItemStack.EMPTY));
    }
}
