package fr.thegostsniperfr.arffornia.client.tutorial;

import net.minecraft.client.Minecraft;

/** Opens a page of the Arffornia GuideME guide (spec 021) through GuideME's client command. */
public final class TutorialGuide {
    public static final String GUIDE = "arffornia:guide";

    private TutorialGuide() {
    }

    public static void open(String page) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.sendCommand("guidemec " + GUIDE + " open arffornia:" + page);
        }
    }
}
