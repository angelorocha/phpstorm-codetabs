package dev.codetabs.ide;

import com.intellij.openapi.application.ApplicationInfo;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import dev.codetabs.core.GitChangeLayout;
import dev.codetabs.core.GitChangeSnapshot;
import dev.codetabs.ide.git.GitChangeOverlay;
import dev.codetabs.ide.git.GitNativeProbe;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.concurrent.atomic.AtomicBoolean;

/** One-shot, manually requested diagnostics for the synthetic integration fixture only. */
final class GitFixtureDiagnostics {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private GitFixtureDiagnostics() { }

    static boolean available(Editor editor) {
        VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
        return file != null && file.isValid() && GitNativeProbe.FILE_NAME.equals(file.getName());
    }

    static void run(final Editor editor, final JComponent owner) {
        if (!available(editor) || editor.isDisposed() || !BUSY.compareAndSet(false, true)) return;
        final Project project = editor.getProject();
        final Document doc = editor.getDocument();
        if (project == null || project.isDisposed()) { BUSY.set(false); return; }
        final long start = System.nanoTime(), stamp = doc.getModificationStamp();
        try {
            ApplicationManager.getApplication().executeOnPooledThread(new Runnable() { public void run() {
                final GitNativeProbe.Evidence[] evidence = new GitNativeProbe.Evidence[1];
                final String[] status = new String[1];
                try {
                    ApplicationManager.getApplication().runReadAction(new Runnable() { public void run() {
                        if (project.isDisposed() || editor.isDisposed() || doc.getModificationStamp() != stamp) return;
                        if (doc.getTextLength() != GitNativeProbe.BASE.length() && doc.getTextLength() != GitNativeProbe.CHANGED.length()) {
                            status[0] = "Open the unchanged synthetic fixture or its prescribed changed variant."; return;
                        }
                        String text = doc.getCharsSequence().toString();
                        if (!GitNativeProbe.isFixture(GitNativeProbe.FILE_NAME, text)) {
                            status[0] = "The document does not match the prescribed fixture."; return;
                        }
                        evidence[0] = GitNativeProbe.capture(Project.class, project, Document.class, doc, text,
                                doc.getLineCount(), ApplicationInfo.getInstance().getBuild().asString());
                    }});
                } catch (ProcessCanceledException canceled) { throw canceled; }
                catch (RuntimeException failure) { status[0] = "Probe failed: " + failure.getClass().getName(); }
                catch (LinkageError failure) { status[0] = "Probe unavailable: " + failure.getClass().getName(); }
                finally { BUSY.set(false); }
                final long elapsed = (System.nanoTime() - start) / 1000000L;
                SwingUtilities.invokeLater(new Runnable() { public void run() {
                    if (!owner.isShowing() || editor.isDisposed() || project.isDisposed() || doc.getModificationStamp() != stamp) return;
                    GitNativeProbe.Evidence result = evidence[0];
                    if (result == null && status[0] == null) return;
                    String text = (result == null ? status[0] : result.report) + "\nElapsed milliseconds: " + elapsed;
                    if (elapsed >= 2000) text += "\nDiagnostic time budget exceeded; preview withheld.";
                    show(owner, text, result == null || elapsed >= 2000 ? null : result.preview);
                }});
            }});
        } catch (RuntimeException failure) { BUSY.set(false); throw failure; }
        catch (LinkageError failure) { BUSY.set(false); throw failure; }
    }

    private static void show(JComponent owner, final String report, final GitChangeSnapshot snapshot) {
        final JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(owner));
        dialog.setTitle("CodeTabs Git Fixture Diagnostics");
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        final JTextArea text = new JTextArea(report, 21, 72);
        text.setEditable(false); text.setCaretPosition(0);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        content.add(new JScrollPane(text), BorderLayout.CENTER);
        if (snapshot != null) {
            JPanel preview = new JPanel(new BorderLayout());
            preview.add(new JLabel("Static fixture preview"), BorderLayout.NORTH);
            JComponent map = new JComponent() {
                protected void paintComponent(Graphics raw) {
                    Graphics2D g = (Graphics2D) raw.create();
                    try {
                        g.setColor(new Color(0x292929)); g.fillRect(0, 0, 84, 108);
                        g.setColor(new Color(0x779F71));
                        for (int i = 0; i < 8; i++) g.fillRect(4, 5 + i * 12, 32 + i % 3 * 8, 2);
                        GitChangeOverlay.paint(g, GitChangeLayout.project(snapshot, 84, 108), 84, 0, true);
                    } finally { g.dispose(); }
                }
            };
            map.setPreferredSize(new Dimension(84, 108));
            preview.add(map, BorderLayout.CENTER); content.add(preview, BorderLayout.EAST);
        }
        JButton copy = new JButton("Copy report");
        copy.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent event) {
            try { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(report), null); }
            catch (IllegalStateException busy) { text.selectAll(); text.requestFocusInWindow(); }
        }});
        JButton close = new JButton("Close");
        close.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent event) { dialog.dispose(); }});
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(copy); buttons.add(close);
        content.add(buttons, BorderLayout.SOUTH); dialog.setContentPane(content);
        dialog.pack(); dialog.setLocationRelativeTo(owner); dialog.setVisible(true);
    }
}
