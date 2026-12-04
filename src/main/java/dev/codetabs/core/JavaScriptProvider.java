package dev.codetabs.core;

import java.util.Locale;

/** Named JavaScript callables and types. Anonymous callbacks are not navigation targets. */
public final class JavaScriptProvider implements SemanticProvider {
    public static boolean supports(String language) {
        String id = language.toLowerCase(Locale.ENGLISH);
        return !id.contains("typescript") && (id.contains("javascript") || id.contains("ecmascript") || "js".equals(id));
    }
    private static boolean callable(SyntaxNode n) {
        return n != null && (n.is("JSFunction") || n.is("JSFunctionExpression") || n.is("JSArrowFunction"));
    }
    private static boolean type(SyntaxNode n) { return n != null && n.is("JSClass"); }
    private static boolean named(String s) { return s != null && s.trim().length() > 0 && s.length() <= 250; }
    private static SyntaxNode initializer(SyntaxNode n) {
        SyntaxNode value = n.element("getInitializer");
        return value != null ? value : n.element("getValue");
    }
    private static SyntaxNode enclosingCallable(SyntaxNode node) {
        int depth = 0;
        for (SyntaxNode p = node.parent(); p != null && depth++ < 128; p = p.parent()) if (callable(p)) return p;
        return null;
    }
    private static SyntaxNode ownerClass(SyntaxNode node) {
        int depth = 0;
        for (SyntaxNode p = node.parent(); p != null && depth++ < 128; p = p.parent()) {
            if (type(p)) return p;
            if (callable(p) || p.is("JSObjectLiteralExpression") || p.is("JSVariable") || p.is("JSProperty")) return null;
        }
        return null;
    }
    private static SyntaxNode objectOwner(SyntaxNode node) {
        SyntaxNode p = node.parent();
        if (p == null || !p.is("JSObjectLiteralExpression")) return null;
        SyntaxNode owner = p.parent();
        if (owner == null || !owner.is("JSVariable") || !named(owner.name())) return null;
        SyntaxNode init = initializer(owner);
        return init != null && init.same(p) ? owner : null;
    }
    private static String context(SyntaxNode owner, String preview) {
        return owner != null && named(owner.name()) ? owner.name() + " / " + preview : preview;
    }
    private static String header(SyntaxNode node, SyntaxNode function, SemanticSource source) {
        SyntaxNode body = function.element("getBody");
        if (body == null) body = function.element("getBlock");
        if (body == null) body = SemanticSource.child(function, "JSBlockStatement", "JSBlock", "JSFunctionBody");
        int end = body != null && body.start() > node.start() && body.start() <= node.end() ? body.start() : Math.min(node.end(), node.start() + 240);
        String header = SemanticSource.clean(source.slice(node.start(), end));
        // Expression-bodied arrows and incomplete PSI may not expose a block.
        int brace = header.indexOf('{');
        return brace >= 0 ? header.substring(0, brace).trim() : header;
    }
    private static boolean computed(SyntaxNode node, SemanticSource source) {
        if (node.flag("isComputedName") || node.flag("isComputed")) return true;
        SyntaxNode id = node.element("getNameIdentifier");
        if (id != null && source.valid(id)) return source.text(id).trim().startsWith("[");
        return SemanticSource.clean(source.slice(node.start(), Math.min(node.end(), node.start() + 120)))
            .matches("(?s)^(?:(?:static|async|get|set)\\s+)*\\*?\\s*\\[.*");
    }
    private static Symbol.Kind methodKind(SyntaxNode node, String name, String header) {
        if ("constructor".equals(name)) return Symbol.Kind.CONSTRUCTOR;
        if (name.startsWith("#") || node.flag("isPrivate")) return Symbol.Kind.PRIVATE;
        if (node.flag("isStatic") || header.matches("(?s)^static\\s+.*")) return Symbol.Kind.STATIC;
        return Symbol.Kind.PUBLIC;
    }
    public Symbol read(SyntaxNode node, SemanticSource source) {
        if (!supports(node.language()) || !source.valid(node)) return null;
        if (type(node)) {
            if (!named(node.name())) return null;
            return source.symbol(node, anchor(node), node.name(), Symbol.Kind.TYPE, header(node,node,source), false);
        }
        if (node.is("JSVariable")) {
            SyntaxNode fn = initializer(node);
            if (!named(node.name()) || !callable(fn) || ownerClass(node) != null) return null;
            return source.symbol(node, anchor(node), node.name()+"()", Symbol.Kind.FUNCTION,
                context(enclosingCallable(node), header(node,fn,source)), enclosingCallable(node)!=null);
        }
        if (node.is("JSProperty")) {
            SyntaxNode owner = objectOwner(node), fn = initializer(node);
            if (fn == null) fn = SemanticSource.child(node, "JSFunction", "JSFunctionExpression", "JSArrowFunction");
            if (owner == null || !callable(fn) || !named(node.name()) || computed(node,source)) return null;
            return source.symbol(node, anchor(node), node.name()+"()", Symbol.Kind.PUBLIC,
                context(owner,header(node,fn,source)), enclosingCallable(owner)!=null);
        }
        if (!callable(node)) return null;
        SyntaxNode parent = node.parent();
        if (parent != null && (parent.is("JSVariable") || parent.is("JSProperty") ||
            parent.is("JSArgumentList") || parent.is("JSCallExpression") || parent.is("JSArrayLiteralExpression") ||
            parent.is("JSReturnStatement") || parent.is("JSAssignmentExpression") || parent.is("JSParenthesizedExpression") ||
            parent.is("JSConditionalExpression"))) return null;
        SyntaxNode owner = ownerClass(node);
        SyntaxNode object = objectOwner(node);
        if (!named(node.name()) || computed(node,source)) return null;
        if (owner == null && object == null && (node.is("JSFunctionExpression") || node.is("JSArrowFunction") || node.flag("isFunctionExpression"))) return null;
        if (owner != null && !named(owner.name())) return null;
        String name = node.name();
        String preview = header(node,node,source);
        // Some PSI versions omit the private-name prefix from getName().
        if (owner != null && !name.startsWith("#") && preview.matches("(?s)^(?:(?:static|async|get|set)\\s+)*\\*?\\s*#.*")) name = "#"+name;
        Symbol.Kind kind = owner != null || object != null ? methodKind(node,name,preview) : Symbol.Kind.FUNCTION;
        SyntaxNode scope = owner != null ? owner : object != null ? object : enclosingCallable(node);
        boolean detailed = owner == null && (object != null ? enclosingCallable(object)!=null : scope != null);
        return source.symbol(node,anchor(node),name+"()",kind,context(scope,preview),detailed);
    }
    private static int anchor(SyntaxNode node) {
        int offset = node.anchor();
        return offset >= node.start() && offset < node.end() ? offset : node.start();
    }
}
