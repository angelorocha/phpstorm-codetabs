package dev.codetabs.ide;

import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiNamedElement;
import dev.codetabs.core.SyntaxNode;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Adapts optional language PSI without linking against a specific language plugin. */
final class PsiSyntaxNode implements SyntaxNode {
    static final class Access {
        private final Map<Class<?>, Set<String>> types = new HashMap<Class<?>, Set<String>>();
        private final Map<Class<?>, Map<String, Method>> methods = new HashMap<Class<?>, Map<String, Method>>();
        private Set<String> types(Class<?> cls) {
            Set<String> names=types.get(cls);
            if (names==null) {
                names=new HashSet<String>(); collect(cls,names); types.put(cls,names);
            }
            return names;
        }
        private void collect(Class<?> cls, Set<String> names) {
            if (cls==null || !names.add(cls.getName())) return;
            String full=cls.getName();
            if (full.startsWith("com.intellij.lang.javascript.") || full.startsWith("com.intellij.psi.css.") || full.startsWith("com.intellij.lang.css.") ||
                full.startsWith("org.jetbrains.plugins.scss.") || full.startsWith("org.jetbrains.plugins.sass.") || full.startsWith("com.intellij.lang.sass.") ||
                full.startsWith("com.intellij.psi.xml.") || full.startsWith("com.intellij.psi.html.") ||
                full.startsWith("com.intellij.psi.impl.source.xml.")) {
                String name=cls.getSimpleName(); names.add(name);
                if (name.endsWith("Impl")) names.add(name.substring(0,name.length()-4));
            }
            for (Class<?> i:cls.getInterfaces()) collect(i,names);
            collect(cls.getSuperclass(),names);
        }
        Object call(Object instance, String name) {
            if (instance==null) return null;
            Class<?> cls=instance.getClass();
            Map<String,Method> cached=methods.get(cls);
            if (cached==null) { cached=new HashMap<String,Method>(); methods.put(cls,cached); }
            try {
                if (!cached.containsKey(name)) {
                    Method method=null;
                    try { method=cls.getMethod(name); } catch (NoSuchMethodException ignored) { }
                    cached.put(name,method);
                }
                Method method=cached.get(name);
                return method==null?null:method.invoke(instance);
            } catch (InvocationTargetException e) {
                Throwable cause=e.getCause();
                if (cause instanceof ProcessCanceledException) throw (ProcessCanceledException)cause;
                return null;
            } catch (Exception ignored) { return null; }
            catch (LinkageError ignored) { return null; }
        }
    }
    private final PsiElement node;
    private final Access access;
    private final TextRange range;
    PsiSyntaxNode(PsiElement node, Access access) { this.node=node; this.access=access; this.range=node.getTextRange(); }
    private SyntaxNode wrap(Object value) { return value instanceof PsiElement ? new PsiSyntaxNode((PsiElement)value,access) : null; }
    public String language() { return node.getLanguage().getID(); }
    public boolean is(String type) {
        if (access.types(node.getClass()).contains(type)) return true;
        // Some historical parsers expose block/list nodes only through element types.
        if (type.indexOf('_')>=0 && node.getNode()!=null) return type.equalsIgnoreCase(node.getNode().getElementType().toString());
        return false;
    }
    public String name() { return node instanceof PsiNamedElement ? ((PsiNamedElement)node).getName() : string("getName"); }
    public String string(String accessor) { Object value=access.call(node,accessor); return value instanceof String?(String)value:null; }
    public boolean flag(String accessor) { return Boolean.TRUE.equals(access.call(node,accessor)); }
    public SyntaxNode element(String accessor) { return wrap(access.call(node,accessor)); }
    public SyntaxNode parent() { return wrap(node.getParent()); }
    public SyntaxNode firstChild() { return wrap(node.getFirstChild()); }
    public SyntaxNode nextSibling() { return wrap(node.getNextSibling()); }
    public int start() { return range==null?-1:range.getStartOffset(); }
    public int end() { return range==null?-1:range.getEndOffset(); }
    public int anchor() { return node.getTextOffset(); }
    public boolean same(SyntaxNode other) { return other instanceof PsiSyntaxNode && ((PsiSyntaxNode)other).node==node; }
}
