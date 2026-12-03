package dev.codetabs.core;

/** Shared document geometry for rendering, navigation and the viewport indicator. */
public final class MinimapLayout {
    private static final int MAX_LINE_PITCH = 3;
    public static final int CONTROL_SIZE = 24;
    public static final int CONTROL_COUNT = 3;

    private MinimapLayout() { }

    public static int contentHeight(int lines, int availableHeight) {
        return (int) Math.min(Math.max(0, availableHeight),
                (long) Math.max(1, lines) * MAX_LINE_PITCH);
    }

    public static int rowStart(int line, int lines, int height) {
        int count = Math.max(1, lines);
        int index = Math.max(0, Math.min(line, count - 1));
        return (int) ((long) index * Math.max(0, height) / count);
    }

    public static int rowEnd(int line, int lines, int height) {
        int count = Math.max(1, lines);
        int index = Math.max(0, Math.min(line, count - 1));
        int end = (int) ((long) (index + 1) * Math.max(0, height) / count);
        return Math.min(Math.max(0, height), Math.max(rowStart(line, lines, height) + 1, end));
    }

    public static int lineForY(int y, int lines, int height) {
        if (lines <= 1 || height <= 0) return 0;
        int pixel = Math.max(0, Math.min(y, height - 1));
        if (height < lines) return MarkerLayout.lineForY(pixel, lines, height);
        return (int) (((long) (pixel + 1) * lines - 1) / height);
    }

    public static boolean needsViewport(int firstLine, int lastLine, int lines) {
        return lines > 1 && (firstLine > 0 || lastLine < lines - 1);
    }

    /** Keep the controls reachable even when both navigation views are hidden. */
    public static int controlPanelWidth(int contentWidth) {
        return Math.max(CONTROL_SIZE, contentWidth);
    }

    public static boolean horizontalControls(int panelWidth) {
        return panelWidth >= CONTROL_SIZE * CONTROL_COUNT;
    }

    public static int controlHeight(int panelWidth) {
        return CONTROL_SIZE * (horizontalControls(panelWidth) ? 1 : CONTROL_COUNT);
    }

    public static int panelWidth(boolean minimap, int mapWidth, boolean markers, int markerWidth) {
        return (minimap ? Math.max(0, mapWidth) : 0) + (markers ? Math.max(0, markerWidth) : 0);
    }
}
