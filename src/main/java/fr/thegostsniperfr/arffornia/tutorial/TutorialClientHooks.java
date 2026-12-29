package fr.thegostsniperfr.arffornia.tutorial;

import fr.thegostsniperfr.arffornia.network.ClientboundAfterTourPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundNextStepsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundPathsPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialActionPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialCardPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialMenuPacket;
import fr.thegostsniperfr.arffornia.network.ClientboundTutorialStepPacket;

/** The client draws the tutorial packets through this sink, set from the client entry point. */
public final class TutorialClientHooks {
    public interface Sink {
        void step(ClientboundTutorialStepPacket packet);

        void action(ClientboundTutorialActionPacket packet);

        void card(ClientboundTutorialCardPacket packet);

        void menu(ClientboundTutorialMenuPacket packet);

        void paths(ClientboundPathsPacket packet);

        void nextSteps(ClientboundNextStepsPacket packet);

        void afterTour(ClientboundAfterTourPacket packet);
    }

    private static final Sink NONE = new Sink() {
        @Override
        public void step(ClientboundTutorialStepPacket packet) {
        }

        @Override
        public void action(ClientboundTutorialActionPacket packet) {
        }

        @Override
        public void card(ClientboundTutorialCardPacket packet) {
        }

        @Override
        public void menu(ClientboundTutorialMenuPacket packet) {
        }

        @Override
        public void paths(ClientboundPathsPacket packet) {
        }

        @Override
        public void nextSteps(ClientboundNextStepsPacket packet) {
        }

        @Override
        public void afterTour(ClientboundAfterTourPacket packet) {
        }
    };

    private static volatile Sink sink = NONE;

    private TutorialClientHooks() {
    }

    public static void set(Sink clientSink) {
        sink = clientSink;
    }

    public static Sink sink() {
        return sink;
    }
}
