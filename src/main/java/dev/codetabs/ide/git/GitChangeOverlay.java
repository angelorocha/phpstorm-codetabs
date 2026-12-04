package dev.codetabs.ide.git;

import dev.codetabs.core.GitChangeLayout;
import dev.codetabs.core.GitChangeType;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** Paint-only overlay; consumes projected immutable data, never queries VCS. */
public final class GitChangeOverlay {
    private static final GitChangeType[] TYPES = GitChangeType.values();
    private static final Color[] DARK = {new Color(0x78C98B), new Color(0x679DE8), new Color(0xEA7379)};
    private static final Color[] LIGHT = {new Color(0x237A39), new Color(0x285FAF), new Color(0xB72F40)};

    private GitChangeOverlay() { }

    public static void paint(Graphics2D graphics, GitChangeLayout layout, int width, int top, boolean dark) {
        if (layout == null || width < 5) return;
        int x = GitChangeLayout.stripX(width);
        Color[] colors = dark ? DARK : LIGHT;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.clipRect(x, top, GitChangeLayout.STRIP_WIDTH, layout.height());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            for (int row = 0; row < layout.height();) {
                int mask = layout.maskAt(row), paintedWidth = layout.paintedWidthAt(row);
                int end = row + 1;
                while (end < layout.height() && layout.maskAt(end) == mask && layout.paintedWidthAt(end) == paintedWidth) end++;
                if (mask == GitChangeType.DELETED.mask) {
                    g.setColor(colors[GitChangeType.DELETED.ordinal()]);
                    g.fillRect(x, top + row, paintedWidth, end - row);
                } else if (mask != 0) {
                    int lane = x;
                    for (GitChangeType type : TYPES) {
                        int size = GitChangeLayout.laneWidth(mask, type);
                        if (size == 0) continue;
                        g.setColor(colors[type.ordinal()]);
                        g.fillRect(lane, top + row, size, end - row);
                        lane += size;
                    }
                }
                row = end;
            }
        } finally { g.dispose(); }
    }

    public static String tooltip(GitChangeLayout layout, int width, int top, int x, int y, String navigationHint) {
        if (layout == null || width < 5) return navigationHint;
        String change = layout.tooltip(x - GitChangeLayout.stripX(width), y - top);
        return change == null ? navigationHint : change + " \u2014 " + navigationHint;
    }
}
