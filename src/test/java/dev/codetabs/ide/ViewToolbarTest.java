package dev.codetabs.ide;

import dev.codetabs.core.MinimapLayout;
import dev.codetabs.core.Options;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;

/** Exercises the display controls on the Swing event dispatch thread without an IDE. */
public final class ViewToolbarTest {
    private static int assertions;
    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
    public static int run() {
        assertions = 0;
        try {
            SwingUtilities.invokeAndWait(new Runnable() {
                public void run() { verify(); }
            });
        } catch (Exception e) { throw new AssertionError(e); }
        return assertions;
    }
    private static void verify() {
        final Options options = new Options();
        final int[] calls = new int[3];
        ViewToolbar toolbar = new ViewToolbar(new ViewToolbar.Listener() {
            public void toggleMinimap() { calls[0]++; options.minimap = !options.minimap; }
            public void toggleBookmarks() { calls[1]++; options.bookmarks = !options.bookmarks; }
            public void moreOptions(JComponent anchor) { calls[2]++; check(anchor instanceof JButton, "menu anchor"); }
        });
        JPanel buttons = (JPanel) toolbar.getComponent(0);
        AbstractButton map = (AbstractButton) buttons.getComponent(0);
        AbstractButton marks = (AbstractButton) buttons.getComponent(1);
        AbstractButton menu = (AbstractButton) buttons.getComponent(2);
        toolbar.sync(options);
        check(map.isSelected() && marks.isSelected(), "both views enabled by default");
        map.doClick(0); toolbar.sync(options);
        check(!map.isSelected() && marks.isSelected(), "bookmarks only");
        check("Show minimap".equals(map.getToolTipText()), "minimap restore tooltip");
        marks.doClick(0); toolbar.sync(options);
        check(!map.isSelected() && !marks.isSelected(), "both views hidden");
        check("Show semantic bookmarks".equals(marks.getToolTipText()), "bookmarks restore tooltip");
        map.doClick(0); toolbar.sync(options);
        check(map.isSelected() && !marks.isSelected(), "minimap only");
        marks.doClick(0); toolbar.sync(options);
        check(map.isSelected() && marks.isSelected(), "restore both views");
        menu.doClick(0);
        check(calls[0] == 2 && calls[1] == 2 && calls[2] == 1, "one callback per click");
        check(map.isFocusable() && marks.isFocusable() && menu.isFocusable(), "keyboard focus");
        check(map.getAccessibleContext().getAccessibleName() != null, "accessible control name");
        options.minimap = false; options.bookmarks = false;
        toolbar.sync(options);
        check(calls[0] == 2 && calls[1] == 2, "external settings sync does not invoke callbacks");
        for (int width : new int[]{24, 27, 48, 71, 72, 84, 138, 222}) {
            toolbar.resizeForWidth(width);
            int height = MinimapLayout.controlHeight(width);
            toolbar.setSize(width, height); toolbar.doLayout(); buttons.doLayout();
            check(toolbar.getPreferredSize().equals(new Dimension(width, height)), "toolbar preferred size " + width);
            for (Component button : buttons.getComponents()) {
                check(button.getWidth() == 24 && button.getHeight() == 24, "button size " + width);
                check(new Rectangle(0, 0, buttons.getWidth(), buttons.getHeight()).contains(button.getBounds()), "button within toolbar " + width);
            }
            check(buttons.getBounds().x + buttons.getWidth() <= width, "controls within panel " + width);
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try {
                toolbar.colors(Color.WHITE, Color.BLACK); toolbar.paint(graphics);
                toolbar.colors(Color.DARK_GRAY, Color.WHITE); toolbar.paint(graphics);
            } finally { graphics.dispose(); }
        }
    }
}
