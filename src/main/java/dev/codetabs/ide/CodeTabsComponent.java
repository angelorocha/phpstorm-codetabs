package dev.codetabs.ide;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.components.ApplicationComponent;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;
import com.intellij.openapi.editor.ex.EditorEx;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vfs.VirtualFile;
import javax.swing.*;
import java.awt.*;
import java.util.*;

/** Owns one independently disposable panel per file editor. */
public final class CodeTabsComponent implements ApplicationComponent {
    private static CodeTabsComponent instance;
    private final Map<Editor, CodeTabsPanel> panels = new IdentityHashMap<Editor, CodeTabsPanel>();
    private final GitChangeCoordinator git = new GitChangeCoordinator();
    private final Disposable lifetime = Disposer.newDisposable();
    private volatile boolean disposed;
    public String getComponentName() { return "CodeTabs"; }
    public void initComponent() {
        instance = this;
        EditorFactory.getInstance().addEditorFactoryListener(new EditorFactoryListener() {
            public void editorCreated(EditorFactoryEvent event) { schedule(event.getEditor()); }
            public void editorReleased(EditorFactoryEvent event) { detach(event.getEditor()); }
        }, lifetime);
        refreshAll();
    }
    private void schedule(final Editor editor) {
        SwingUtilities.invokeLater(new Runnable() { public void run() { if (!disposed) attach(editor); } });
    }
    static void refreshAll() {
        final CodeTabsComponent owner = instance;
        if (owner == null) return;
        SwingUtilities.invokeLater(new Runnable() { public void run() {
            if (owner.disposed) return;
            OptionsRefresh.apply(owner);
        }});
    }
    private static final class OptionsRefresh {
        static void apply(CodeTabsComponent owner) {
            for (Editor editor : EditorFactory.getInstance().getAllEditors()) owner.attach(editor);
        }
    }
    private void attach(Editor editor) {
        if (editor.isDisposed() || !(editor instanceof EditorEx) || editor.getProject() == null || editor.getProject().isDisposed()) return;
        if (editor.isOneLineMode() || !mainEditor(editor)) return;
        VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
        if (file == null || !file.isValid()) return;
        dev.codetabs.core.Options options = Settings.load();
        CodeTabsPanel existing = panels.get(editor);
        if (!options.enabled) { detach(editor); return; }
        if (existing != null) { existing.updateOptions(options); return; }
        JComponent host = editor.getComponent();
        if (!(host.getLayout() instanceof BorderLayout)) return;
        BorderLayout layout = (BorderLayout) host.getLayout();
        if (layout.getLayoutComponent(BorderLayout.EAST) != null || layout.getLayoutComponent(BorderLayout.LINE_END) != null) return;
        CodeTabsPanel panel = new CodeTabsPanel((EditorEx) editor, options, git);
        panels.put(editor, panel);
        host.add(panel, BorderLayout.EAST);
        host.revalidate(); host.repaint();
        panel.start();
    }
    private static boolean mainEditor(Editor editor) {
        try {
            Object kind = Editor.class.getMethod("getEditorKind").invoke(editor);
            return "MAIN_EDITOR".equals(String.valueOf(kind));
        } catch (NoSuchMethodException ignored) { return true; }
        catch (Exception ignored) { return false; }
    }
    private void detach(Editor editor) {
        CodeTabsPanel panel = panels.remove(editor);
        if (panel != null) {
            Container host = panel.getParent();
            panel.close();
            if (host != null) { host.remove(panel); host.revalidate(); host.repaint(); }
        }
    }
    public void disposeComponent() {
        disposed = true;
        Disposer.dispose(lifetime);
        Runnable close = new Runnable() { public void run() {
            for (Editor editor : new ArrayList<Editor>(panels.keySet())) detach(editor);
            git.close();
        }};
        if (SwingUtilities.isEventDispatchThread()) close.run(); else SwingUtilities.invokeLater(close);
        if (instance == this) instance = null;
    }
}
