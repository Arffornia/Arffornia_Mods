package fr.thegostsniperfr.arffornia.client.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundUpdateTargetNamePacket;

/** When the HUD's goal line would compete with the tutorial step on screen. */
final class GoalLine {
    private GoalLine() {
    }

    /** "Follow the tour" says nothing its own steps do not; "Pick your next goal", a lesson to take and a module to deliver are actions: under a step that asks for something else, the player would see two. */
    static boolean hidden(ClientboundUpdateTargetNamePacket.Kind goal, boolean stepShown, String stepWaitsOn) {
        return stepShown && (goal == ClientboundUpdateTargetNamePacket.Kind.TOUR || goal == ClientboundUpdateTargetNamePacket.Kind.LESSON || goal == ClientboundUpdateTargetNamePacket.Kind.MODULE || goal == ClientboundUpdateTargetNamePacket.Kind.CHOOSE && !stepWaitsOn.equals("milestone_targeted"));
    }
}
