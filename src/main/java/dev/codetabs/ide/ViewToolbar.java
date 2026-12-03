package dev.codetabs.ide;

import dev.codetabs.core.MinimapLayout;
import dev.codetabs.core.Options;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

/** Compact, keyboard-accessible display controls independent of the editor APIs. */
final class ViewToolbar extends JPanel {
    interface Listener {
        void toggleMinimap();
        void toggleBookmarks();
        void moreOptions(JComponent anchor);
    }

    private final JToggleButton minimap = new JToggleButton();
    private final JToggleButton bookmarks = new JToggleButton();
    private final JButton more = new JButton();
    private final JPanel buttons = new JPanel();
    private Color ink = Color.GRAY;
    private Color surface = Color.WHITE;

    ViewToolbar(final Listener listener) {
        super(new BorderLayout());
        setOpaque(false);
        buttons.setOpaque(false);
        configure(minimap, 0, "Toggle minimap");
        configure(bookmarks, 1, "Toggle semantic bookmarks");
        configure(more, 2, "More CodeTabs options");
        minimap.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { listener.toggleMinimap(); }
        });
        bookmarks.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { listener.toggleBookmarks(); }
        });
        more.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) { listener.moreOptions(more); }
        });
        buttons.add(minimap); buttons.add(bookmarks); buttons.add(more);
        add(buttons, BorderLayout.EAST);
        resizeForWidth(MinimapLayout.CONTROL_SIZE);
    }

    private void configure(AbstractButton button, int kind, String name) {
        button.setIcon(new ControlIcon(kind));
        button.setToolTipText(name);
        button.getAccessibleContext().setAccessibleName(name);
        button.setFocusable(true);
        button.setRolloverEnabled(true);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorder(BorderFactory.createEmptyBorder());
        button.setMargin(new Insets(0, 0, 0, 0));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setPreferredSize(new Dimension(MinimapLayout.CONTROL_SIZE, MinimapLayout.CONTROL_SIZE));
    }

    void resizeForWidth(int width) {
        boolean horizontal = MinimapLayout.horizontalControls(width);
        int size = MinimapLayout.CONTROL_SIZE;
        int height = MinimapLayout.controlHeight(width);
        buttons.setLayout(new GridLayout(horizontal ? 1 : 3, horizontal ? 3 : 1));
        buttons.setPreferredSize(new Dimension(horizontal ? size * 3 : size, height));
        setPreferredSize(new Dimension(width, height));
        revalidate();
    }

    void sync(Options options) {
        minimap.setSelected(options.minimap);
        bookmarks.setSelected(options.bookmarks);
        minimap.setToolTipText(options.minimap ? "Hide minimap" : "Show minimap");
        bookmarks.setToolTipText(options.bookmarks ? "Hide semantic bookmarks" : "Show semantic bookmarks");
        repaint();
    }

    void colors(Color background, Color foreground) {
        if (!surface.equals(background) || !ink.equals(foreground)) {
            surface = background; ink = foreground; repaint();
        }
    }

    private Color mix(Color a, Color b, double amount) {
        return new Color((int)(a.getRed()*(1-amount)+b.getRed()*amount),
                (int)(a.getGreen()*(1-amount)+b.getGreen()*amount),
                (int)(a.getBlue()*(1-amount)+b.getBlue()*amount));
    }

    private final class ControlIcon implements Icon {
        private final int kind;
        ControlIcon(int kind) { this.kind = kind; }
        public int getIconWidth() { return 22; }
        public int getIconHeight() { return 22; }
        public void paintIcon(Component component, Graphics raw, int x, int y) {
            AbstractButton button = (AbstractButton) component;
            ButtonModel model = button.getModel();
            Graphics2D g = (Graphics2D) raw.create();
            try {
                g.translate(x, y);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean active = kind != 2 && model.isSelected();
                boolean dark = surface.getRed()*.299 + surface.getGreen()*.587 + surface.getBlue()*.114 < 140;
                Color accent = dark ? new Color(159, 193, 248) : new Color(45, 90, 164);
                if (active || model.isRollover() || model.isPressed()) {
                    g.setColor(mix(surface, active ? accent : ink, model.isPressed() ? .32 : .17));
                    g.fillRoundRect(1, 1, 20, 20, 5, 5);
                }
                if (button.hasFocus()) {
                    g.setColor(accent); g.drawRoundRect(1, 1, 19, 19, 5, 5);
                }
                g.setColor(active ? accent : mix(surface, ink, kind == 2 || model.isRollover() ? .85 : .58));
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (kind == 0) {
                    g.drawRoundRect(5, 4, 11, 14, 2, 2);
                    g.drawLine(8, 8, 13, 8); g.drawLine(8, 11, 12, 11); g.drawLine(8, 14, 13, 14);
                } else if (kind == 1) {
                    g.drawPolygon(new int[]{6, 15, 15, 11, 6}, new int[]{4, 4, 18, 14, 18}, 5);
                } else {
                    for (int i = 0; i < 3; i++) g.fillOval(10, 5 + i * 5, 3, 3);
                }
            } finally { g.dispose(); }
        }
    }
}
