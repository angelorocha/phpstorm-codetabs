package dev.codetabs.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Groups nearby anchors without moving them out of their document order. */
public final class MarkerLayout {
    private MarkerLayout() { }

    public static final class Group {
        public final int top, height;
        public final List<Symbol> symbols;
        Group(int top, int height, List<Symbol> symbols) {
            this.top = top; this.height = height;
            this.symbols = Collections.unmodifiableList(new ArrayList<Symbol>(symbols));
        }
    }

    public static int yForLine(int line, int lines, int height) {
        return (int) ((long) Math.max(0, Math.min(line, lines - 1)) * Math.max(0, height - 1)
                / Math.max(1, lines - 1));
    }

    public static int lineForY(int y, int lines, int height) {
        return (int) Math.round((double) Math.max(0, Math.min(y, height - 1))
                * Math.max(0, lines - 1) / Math.max(1, height - 1));
    }

    public static List<Group> layout(List<Symbol> symbols, int lines, int height, int badgeHeight) {
        List<Group> result = new ArrayList<Group>();
        if (height <= 0 || badgeHeight <= 0 || symbols.isEmpty()) return result;
        int size = Math.min(height, badgeHeight), previous = -size - 2;
        List<Symbol> current = new ArrayList<Symbol>();
        for (Symbol symbol : symbols) {
            int top = Math.max(0, Math.min(height - size, MinimapLayout.rowStart(symbol.line, lines, height) - size / 2));
            if (!current.isEmpty() && top >= previous + size + 2) {
                result.add(new Group(previous, size, current));
                current.clear();
            }
            if (current.isEmpty()) previous = top;
            current.add(symbol);
        }
        if (!current.isEmpty()) result.add(new Group(previous, size, current));
        return result;
    }

    public static Symbol active(List<Symbol> symbols, int offset) {
        Symbol best = null;
        for (Symbol symbol : symbols) {
            if (symbol.startOffset <= offset && offset < symbol.endOffset &&
                (best == null || symbol.startOffset > best.startOffset ||
                 (symbol.startOffset == best.startOffset &&
                  ((symbol.legacy && best.legacy) || symbol.endOffset <= best.endOffset)))) best = symbol;
        }
        return best;
    }
}
