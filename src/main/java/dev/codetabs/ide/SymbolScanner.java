package dev.codetabs.ide;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiNamedElement;
import dev.codetabs.core.Symbol;

import java.lang.reflect.Method;
import java.util.*;
import java.util.regex.Pattern;

/** Reads declaration PSI rather than matching function-like text in comments or strings. */
final class SymbolScanner {
    private static final int MAX_NODES = 120000, MAX_SYMBOLS = 4000;
    private static final Pattern PRIVATE = Pattern.compile("\\bprivate\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROTECTED = Pattern.compile("\\bprotected\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STATIC = Pattern.compile("\\bstatic\\b", Pattern.CASE_INSENSITIVE);
    private final Map<Class<?>, Integer> kinds = new HashMap<Class<?>, Integer>();

    List<Symbol> scan(Project project, Document document) {
        PsiDocumentManager manager = PsiDocumentManager.getInstance(project);
        if (!manager.isCommitted(document)) return null;
        PsiFile file = manager.getPsiFile(document);
        if (file == null) return Collections.emptyList();
        List<Symbol> result = new ArrayList<Symbol>();
        Set<String> seen = new HashSet<String>();
        int visited = 0;
        for (PsiFile root : file.getViewProvider().getAllFiles()) {
            PsiElement node = root.getFirstChild();
            while (node != null && visited++ < MAX_NODES && result.size() < MAX_SYMBOLS) {
                com.intellij.openapi.progress.ProgressManager.checkCanceled();
                int type = classify(node.getClass());
                if (type != 0) {
                    Symbol symbol = make(node, document, type);
                    if (symbol != null && seen.add(symbol.offset + ":" + symbol.name)) result.add(symbol);
                }
                PsiElement child = node.getFirstChild();
                if (child != null) { node = child; continue; }
                while (node != null && node != root && node.getNextSibling() == null) node = node.getParent();
                node = node == null || node == root ? null : node.getNextSibling();
            }
        }
        Collections.sort(result, new Comparator<Symbol>() {
            public int compare(Symbol a, Symbol b) { return a.offset < b.offset ? -1 : a.offset == b.offset ? 0 : 1; }
        });
        return result;
    }

    private int classify(Class<?> cls) {
        Integer cached = kinds.get(cls);
        if (cached != null) return cached;
        int result = 0;
        if (hasType(cls, "com.jetbrains.php.lang.psi.elements.Method")) result = 2;
        else if (hasType(cls, "com.jetbrains.php.lang.psi.elements.PhpClass")) result = 1;
        else if (hasType(cls, "com.jetbrains.php.lang.psi.elements.Function")) result = 3;
        else if (hasType(cls, "com.intellij.lang.javascript.psi.ecmal4.JSClass") ||
                hasType(cls, "com.intellij.lang.javascript.psi.JSClass") ||
                hasType(cls, "com.intellij.lang.javascript.psi.ecma6.TypeScriptInterface")) result = 1;
        else if (hasType(cls, "com.intellij.lang.javascript.psi.JSFunction")) result = 3;
        kinds.put(cls, result);
        return result;
    }

    private static boolean hasType(Class<?> type, String name) {
        if (type == null) return false;
        if (name.equals(type.getName())) return true;
        for (Class<?> iface : type.getInterfaces()) if (hasType(iface, name)) return true;
        return hasType(type.getSuperclass(), name);
    }

    private static Symbol make(PsiElement node, Document doc, int type) {
        String name = node instanceof PsiNamedElement ? ((PsiNamedElement) node).getName() : readName(node);
        if (name == null || name.trim().length() == 0 || name.length() > 250) return null;
        TextRange range = node.getTextRange();
        if (range == null || range.getLength() == 0) return null;
        int start = node.getTextOffset(), end = Math.min(doc.getTextLength(), range.getEndOffset());
        if (start < range.getStartOffset() || start >= end) start = range.getStartOffset();
        if (start < 0 || start >= end || start >= doc.getTextLength()) return null;
        int line = doc.getLineNumber(start);
        int headerStart = Math.max(range.getStartOffset(), doc.getLineStartOffset(line));
        int headerEnd = Math.min(end, Math.min(headerStart + 240, doc.getTextLength()));
        CharSequence chars = doc.getCharsSequence();
        String header = chars.subSequence(headerStart, headerEnd).toString();
        int brace = header.indexOf('{');
        if (brace >= 0) header = header.substring(0, brace);
        int semicolon = header.indexOf(';');
        if (semicolon >= 0) header = header.substring(0, semicolon + 1);
        header = header.replaceAll("\\s+", " ").trim();
        // PHP methods may put modifiers on earlier lines; use the language modifier when available.
        Symbol.Kind kind = Symbol.Kind.FUNCTION;
        if (type == 1) kind = Symbol.Kind.TYPE;
        else if (type == 2 || isJsMethod(node)) {
            if ("__construct".equalsIgnoreCase(name) || "constructor".equals(name)) kind = Symbol.Kind.CONSTRUCTOR;
            else if (modifier(node, "isPrivate") || PRIVATE.matcher(header).find()) kind = Symbol.Kind.PRIVATE;
            else if (modifier(node, "isProtected") || PROTECTED.matcher(header).find()) kind = Symbol.Kind.PROTECTED;
            else if (modifier(node, "isStatic") || STATIC.matcher(header).find()) kind = Symbol.Kind.STATIC;
            else kind = Symbol.Kind.PUBLIC;
        }
        return new Symbol(type == 1 ? name : name + "()", kind, start, end, line, header);
    }
    private static boolean isJsMethod(PsiElement node) {
        PsiElement parent = node.getParent();
        for (int i = 0; parent != null && i < 3; i++, parent = parent.getParent()) {
            if (hasType(parent.getClass(), "com.intellij.lang.javascript.psi.JSFunction")) return false;
            if (hasType(parent.getClass(), "com.intellij.lang.javascript.psi.ecmal4.JSClass") ||
                hasType(parent.getClass(), "com.intellij.lang.javascript.psi.JSClass")) return true;
        }
        return false;
    }
    private static String readName(PsiElement element) {
        Object value = invoke(element, "getName");
        return value instanceof String ? (String) value : null;
    }
    private static boolean modifier(PsiElement element, String name) {
        Object direct = invoke(element, name);
        if (Boolean.TRUE.equals(direct)) return true;
        Object modifiers = invoke(element, "getModifier");
        return modifiers != null && Boolean.TRUE.equals(invoke(modifiers, name));
    }
    private static Object invoke(Object instance, String name) {
        try { Method m = instance.getClass().getMethod(name); return m.invoke(instance); }
        catch (Exception ignored) { return null; }
    }
}
