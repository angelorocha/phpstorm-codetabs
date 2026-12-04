package dev.codetabs.ide;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import dev.codetabs.core.Options;
import javax.swing.*;
import java.awt.*;

public final class CodeTabsConfigurable implements Configurable {
    private JPanel panel;
    private JCheckBox enabled, minimap, bookmarks, expanded, privateMethods, types, preview, gitChanges;
    private JSpinner width;
    private JComboBox density;
    public String getDisplayName() { return "CodeTabs"; }
    public String getHelpTopic() { return null; }
    public JComponent createComponent() {
        panel = new JPanel(new GridBagLayout());
        enabled = new JCheckBox("Enable CodeTabs");
        minimap = new JCheckBox("Show code minimap");
        gitChanges = new JCheckBox("Show Git changes");
        gitChanges.setToolTipText("Highlight uncommitted changes in the minimap when Git integration is available.");
        bookmarks = new JCheckBox("Show semantic bookmarks");
        expanded = new JCheckBox("Show names on tabs");
        privateMethods = new JCheckBox("Show private methods");
        types = new JCheckBox("Show type declarations");
        preview = new JCheckBox("Show signature and line preview on hover");
        width = new JSpinner(new SpinnerNumberModel(84, 48, 180, 4));
        GridBagConstraints c = new GridBagConstraints(); c.gridx = 0; c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(4, 8, 4, 8); c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
        for (JCheckBox box : new JCheckBox[]{enabled,minimap,gitChanges,bookmarks,expanded,privateMethods,types,preview}) { c.gridy++; panel.add(box,c); }
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.add(new JLabel("Minimap width (px):  ")); row.add(width); c.gridy++; panel.add(row,c);
        density = new JComboBox(new String[]{"Essential", "Detailed"});
        JPanel densityRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        densityRow.add(new JLabel("Semantic bookmark density:  ")); densityRow.add(density);
        density.setToolTipText("Applies to JavaScript, stylesheets and HTML; PHP and TypeScript are unchanged.");
        c.gridy++; panel.add(densityRow,c);
        JButton defaults = new JButton("Restore defaults"); defaults.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) { fill(new Options()); }
        });
        c.gridy++; c.fill = GridBagConstraints.NONE; panel.add(defaults,c);
        JPanel author = new JPanel(new GridLayout(0, 1, 0, 2));
        author.setBorder(BorderFactory.createTitledBorder("Author"));
        author.add(new JLabel("Angelo Rocha"));
        author.add(link("Website", "https://angelorocha.com.br"));
        author.add(link("LinkedIn", "https://www.linkedin.com/in/angelorocha/"));
        c.gridy++; c.fill = GridBagConstraints.HORIZONTAL; panel.add(author,c);
        c.gridy++; c.weighty = 1; panel.add(new JPanel(),c);
        reset(); return panel;
    }
    private JButton link(String label, final String url) {
        final JButton button = new JButton(label + ": " + url);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                try {
                    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
                        throw new java.io.IOException("Browser opening is unavailable");
                    Desktop.getDesktop().browse(new java.net.URI(url));
                } catch (Exception failure) {
                    JOptionPane.showMessageDialog(panel, "Open this address in your browser:\n" + url,
                        "CodeTabs", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        });
        return button;
    }
    private Options read() {
        Options o = new Options(); o.enabled=enabled.isSelected(); o.minimap=minimap.isSelected(); o.bookmarks=bookmarks.isSelected();
        o.expanded=expanded.isSelected(); o.privateMethods=privateMethods.isSelected(); o.types=types.isSelected();
        o.gitChanges=gitChanges.isSelected(); o.preview=preview.isSelected(); o.detailed=density.getSelectedIndex()==1; o.width=((Number)width.getValue()).intValue(); return o;
    }
    private void fill(Options o) {
        enabled.setSelected(o.enabled); minimap.setSelected(o.minimap); gitChanges.setSelected(o.gitChanges); bookmarks.setSelected(o.bookmarks); expanded.setSelected(o.expanded);
        privateMethods.setSelected(o.privateMethods); types.setSelected(o.types); preview.setSelected(o.preview); width.setValue(o.width); density.setSelectedIndex(o.detailed?1:0);
    }
    public boolean isModified() { return panel != null && !read().same(Settings.load()); }
    public void apply() throws ConfigurationException { if(panel != null) Settings.save(read()); }
    public void reset() { if(panel != null) fill(Settings.load()); }
    public void disposeUIResources() { panel = null; }
}
