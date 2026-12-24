package fr.thegostsniperfr.arffornia.client.report;

import fr.thegostsniperfr.arffornia.report.ReportText;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The last error lines of the game log, each with the exception under it. No other level is read: chat is logged as INFO. */
public final class ErrorLines {
    private static final int TAIL_BYTES = 256 * 1024;
    /** Cut before any pattern runs: their cost grows with the square of a line's length. */
    private static final int MAX_READ_LINE = 1000;
    private static final Pattern ERROR = Pattern.compile("^\\[.{0,40}\\] \\[[^\\]]*/(?:ERROR|FATAL)\\].*");
    private static final Pattern EXCEPTION = Pattern.compile("^(?:Caused by: )?(?:[a-z_$][\\w$]*\\.)+[A-Z][\\w$]*(?:Exception|Error|Throwable)\\b.*");

    private ErrorLines() {
    }

    /** Empty when the log cannot be read: a report without it is still useful. */
    static List<String> read(Path log) {
        try (RandomAccessFile file = new RandomAccessFile(log.toFile(), "r")) {
            long start = Math.max(0, file.length() - TAIL_BYTES);
            file.seek(start);
            byte[] tail = new byte[(int) (file.length() - start)];
            file.readFully(tail);
            return last(new String(tail, StandardCharsets.UTF_8).lines().toList());
        } catch (IOException e) {
            return List.of();
        }
    }

    static List<String> last(List<String> log) {
        List<String> found = new ArrayList<>();
        boolean isInsideError = false;
        for (String whole : log) {
            String line = whole.length() > MAX_READ_LINE ? whole.substring(0, MAX_READ_LINE) : whole;
            boolean isError = ERROR.matcher(line).matches();
            if (isError || isInsideError && EXCEPTION.matcher(line).matches()) {
                found.add(LogRedactor.redact(line));
            }
            isInsideError = isError || isInsideError && !line.startsWith("[");
        }
        return ReportText.errorLines(found);
    }
}
