package fr.thegostsniperfr.arffornia.report;

import com.google.gson.JsonObject;

import java.util.concurrent.CompletableFuture;

/** Where problem reports go: the website ({@link HttpReportDesk}), or a recorder in GameTests. */
public interface ReportDesk {
    /** Sending the same report {@code id} twice gives the same number. Never completes exceptionally. */
    CompletableFuture<Reply> send(JsonObject report);

    enum Status { SENT, LIMIT, WAIT, FAILED }

    /** {@code value}: the report number when sent, the minutes to wait at the limit, else 0. */
    record Reply(Status status, int value) {
        public static Reply sent(int number) {
            return new Reply(Status.SENT, number);
        }

        public static Reply limit(int retryAfterSeconds) {
            return new Reply(Status.LIMIT, Math.max(1, Math.ceilDiv(retryAfterSeconds, 60)));
        }

        public static Reply of(Status status) {
            return new Reply(status, 0);
        }
    }
}
