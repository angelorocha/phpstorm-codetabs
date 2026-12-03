package dev.codetabs.core;

import java.util.Locale;

/** Shared semantics for CSS and the Sass syntaxes; block boundaries come from PSI. */
public final class StylesheetProvider implements SemanticProvider {
    private static boolean supports(String language) {
        String id=language.toLowerCase(Locale.ENGLISH);
        return "css".equals(id)||"scss".equals(id)||"sass".equals(id);
    }
    private static boolean ruleset(SyntaxNode n) {
        return n.is("CssRuleset") || n.is("SassScssRuleset") || n.is("ScssRuleset") || n.is("SassRuleset") || n.is("CSS_RULESET") || n.is("SCSS_RULESET") || n.is("SASS_RULESET");
    }
    private static boolean property(SyntaxNode n) {
        return n.is("SassScssPropertyRuleset") || n.is("CssDeclaration") || n.is("CssProperty") || n.is("ScssPropertyRuleset") || n.is("SassPropertyRuleset");
    }
    private static SyntaxNode block(SyntaxNode n) {
        SyntaxNode b=n.element("getBlock");
        if (b==null) b=SemanticSource.child(n,"CssBlock","CssRulesetBlock","SassScssBlock","ScssBlock","SassBlock","CssDeclarationBlock","CSS_BLOCK","CSS_RULESET_BLOCK","SCSS_BLOCK","SASS_BLOCK","CssRulesetList","CssDeclarationList","CSS_RULESET_LIST");
        return b;
    }
    private static String header(SyntaxNode node, SemanticSource source) {
        SyntaxNode b=block(node);
        int end = source.valid(b) && b.start()>node.start() && b.start()<=node.end() ? b.start() : -1;
        // Historical at-rule PSI can expose an opening brace as a direct token.
        int count=0;
        for (SyntaxNode child=node.firstChild();child!=null && count++<256;child=child.nextSibling()) {
            if (child.end()-child.start()==1 && "{".equals(source.text(child))) {
                if (end<0 || child.start()<end) end=child.start();
                break;
            }
        }
        if (end<=node.start()) return "";
        String value=SemanticSource.clean(source.slice(node.start(),end));
        return value.endsWith("{") ? value.substring(0,value.length()-1).trim() : value;
    }
    private static Symbol.Kind atKind(String header) {
        String word=header.split("[\\s(]",2)[0].toLowerCase(Locale.ENGLISH);
        if ("@mixin".equals(word)) return Symbol.Kind.MIXIN;
        if ("@function".equals(word)) return Symbol.Kind.STYLE_FUNCTION;
        if ("@keyframes".equals(word)||word.matches("@-[a-z]+-keyframes")) return Symbol.Kind.ANIMATION;
        if ("@media".equals(word)||"@supports".equals(word)||"@layer".equals(word)||"@container".equals(word)||"@font-face".equals(word)) return Symbol.Kind.DIRECTIVE;
        return null;
    }
    private static boolean atRule(SyntaxNode n, SemanticSource source) {
        if (property(n) || n.is("CssBlock") || n.is("SassScssBlock") || n.is("CssFile")) return false;
        // An at-rule must have its own block and a leading at-keyword in its PSI header.
        // Never recognize an arbitrary descendant's text as a declaration.
        return source.slice(n.start(),Math.min(n.end(),n.start()+1)).equals("@") && header(n,source).length()>0;
    }
    public Symbol read(SyntaxNode node, SemanticSource source) {
        if (!supports(node.language()) || !source.valid(node) || property(node)) return null;
        if (atRule(node,source)) {
            String header=header(node,source);
            Symbol.Kind kind=atKind(header);
            if (kind==null) return null;
            if ((kind==Symbol.Kind.MIXIN||kind==Symbol.Kind.STYLE_FUNCTION) && "css".equalsIgnoreCase(node.language())) return null;
            if ((kind==Symbol.Kind.MIXIN||kind==Symbol.Kind.STYLE_FUNCTION||kind==Symbol.Kind.ANIMATION) && header.indexOf(' ')<0) return null;
            return source.symbol(node,node.start(),header,kind,header,false);
        }
        if (!ruleset(node)) return null;
        SyntaxNode selectors=node.element("getSelectorList");
        if (selectors==null) selectors=SemanticSource.child(node,"CssSelectorList","SassScssSelectorList","CSS_SELECTOR_LIST");
        String label=source.valid(selectors) ? SemanticSource.clean(source.text(selectors)) : header(node,source);
        if (label.length()==0 || label.startsWith("@") || label.startsWith("$")) return null;
        // Exclude keyframe steps even when the PSI represents them as rulesets.
        boolean nested=false;
        String context="";
        int depth=0;
        for (SyntaxNode p=node.parent();p!=null && depth++<128;p=p.parent()) {
            if (!supports(p.language())) break;
            if (p.is("CssKeyframesRule")) return null;
            if (property(p)) return null;
            if (atRule(p,source)) {
                String parentHeader=header(p,source);
                if (atKind(parentHeader)==Symbol.Kind.ANIMATION) return null;
                if (context.length()==0) context=parentHeader;
            } else if (ruleset(p)) {
                nested=true;
                if (context.length()==0) context=header(p,source);
            }
        }
        Symbol.Kind kind=label.startsWith("%")?Symbol.Kind.PLACEHOLDER:Symbol.Kind.SELECTOR;
        return source.symbol(node,node.start(),label,kind,context.length()==0?label:context+" / "+label,nested && kind!=Symbol.Kind.PLACEHOLDER);
    }
}
