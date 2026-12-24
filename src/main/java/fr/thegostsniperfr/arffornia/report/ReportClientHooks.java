package fr.thegostsniperfr.arffornia.report;

import fr.thegostsniperfr.arffornia.network.ClientboundProblemReportResultPacket;

/** The client side of problem reports, set by the client entry point; does nothing on a dedicated server. */
public final class ReportClientHooks {
    public interface Sink {
        void open(String message);

        void result(ClientboundProblemReportResultPacket packet);
    }

    private static volatile Sink sink = new Sink() {
        @Override
        public void open(String message) {
        }

        @Override
        public void result(ClientboundProblemReportResultPacket packet) {
        }
    };

    private ReportClientHooks() {
    }

    public static void set(Sink clientSink) {
        sink = clientSink;
    }

    public static Sink sink() {
        return sink;
    }
}
