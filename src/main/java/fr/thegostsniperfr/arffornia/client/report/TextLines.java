package fr.thegostsniperfr.arffornia.client.report;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Word wrap that keeps the position of every line in the text, so a caret can be placed in it. */
final class TextLines {
    /** Characters {@code start} (inclusive) to {@code end} (exclusive); a line keeps the space it broke at. */
    record Line(int start, int end) {
    }

    private TextLines() {
    }

    static List<Line> wrap(String text, double maxWidth, ToDoubleFunction<String> width) {
        List<Line> lines = new ArrayList<>();
        int start = 0;
        int lastSpace = -1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == ' ') {
                lastSpace = i;
            } else if (i > start && width.applyAsDouble(text.substring(start, i + 1)) > maxWidth) {
                int end = lastSpace >= start ? lastSpace + 1 : i;
                lines.add(new Line(start, end));
                start = end;
            }
        }
        lines.add(new Line(start, text.length()));
        return lines;
    }

    /** Clipboard text for one sentence: line breaks become spaces, and what does not fit is cut. */
    static String pasted(String clipboard, int room) {
        String oneLine = clipboard.replaceAll("\\s", " ");
        return oneLine.substring(0, Math.min(oneLine.length(), room));
    }

    static int lineOf(List<Line> lines, int position) {
        for (int i = 0; i < lines.size(); i++) {
            if (position < lines.get(i).end()) {
                return i;
            }
        }
        return lines.size() - 1;
    }

    /** The last caret position that is still on this row: the end of a row is the start of the next one. */
    static int lastCaret(List<Line> lines, int row) {
        Line line = lines.get(row);
        return row == lines.size() - 1 ? line.end() : Math.max(line.start(), line.end() - 1);
    }
}
