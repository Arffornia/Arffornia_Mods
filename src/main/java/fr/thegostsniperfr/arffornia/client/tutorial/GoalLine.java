package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;

/** When the HUD's goal line would compete with the tutorial step on screen. */
final class GoalLine {
    private GoalLine() {
    }

    /** "Pick your next goal" is an action: under a step that asks for something else, the player would see two. */
    static boolean hidden(ClientboundUpdateTargetNamePacket.Kind goal, boolean stepShown, String stepWaitsOn) {
        return goal == ClientboundUpdateTargetNamePacket.Kind.CHOOSE && stepShown && !stepWaitsOn.equals("milestone_targeted");
    }
}
