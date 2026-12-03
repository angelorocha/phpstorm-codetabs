package dev.codetabs.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** HTML landmarks and literal ID-bearing elements. */
public final class HtmlProvider implements SemanticProvider {
    private static final Set<String> LANDMARKS = new HashSet<String>(Arrays.asList(
        "head", "body", "header", "nav", "main", "section", "article", "aside", "footer", "form", "dialog", "template"));
    public Symbol read(SyntaxNode node, SemanticSource source) {
        if (!node.is("XmlTag") || !source.valid(node)) return null;
        String language = node.language().toLowerCase(Locale.ENGLISH);
        if (!language.contains("html") && !node.is("HtmlTag")) return null;
        String tag = node.name();
        if (tag == null || tag.length() == 0) return null;
        String normalized = tag.toLowerCase(Locale.ENGLISH);
        boolean structural = LANDMARKS.contains(normalized);
        // External scripts do not represent an embedded source block.
        boolean script = "script".equals(normalized) && attribute(node,"src",source) == null;
        boolean style = "style".equals(normalized);
        structural = structural || script || style;
        String id = attribute(node,"id",source);
        boolean literal = id != null && id.trim().length() > 0 && !dynamic(id);
        if (!structural && !literal) return null;
        String label = literal ? "#" + id : normalized;
        return source.symbol(node,node.start(),label,Symbol.Kind.SECTION,
            "<"+tag+(literal ? " id=\""+id+"\"" : "")+">",!structural);
    }
    private static String attribute(SyntaxNode tag, String name, SemanticSource source) {
        int count=0;
        for (SyntaxNode n=tag.firstChild(); n!=null && count++<256; n=n.nextSibling()) {
            if (!n.is("XmlAttribute") || !name.equalsIgnoreCase(n.name())) continue;
            SyntaxNode value=n.element("getValueElement");
            if (!source.valid(value)) return "";
            // Do not evaluate template expressions or read an unbounded attribute.
            String raw=source.text(value);
            if (value.end()-value.start()>SemanticSource.MAX_HEADER) return null;
            if (dynamic(raw)) return null;
            String decoded=n.string("getValue");
            if (decoded!=null) return decoded;
            if (raw.length()>=2 && ((raw.charAt(0)=='\'' && raw.endsWith("'")) || (raw.charAt(0)=='\"' && raw.endsWith("\"")))) return raw.substring(1,raw.length()-1);
            return raw;
        }
        return null;
    }
    private static boolean dynamic(String value) {
        return value.contains("<?") || value.contains("<%") || value.contains("{{") || value.contains("${") || value.contains("{%");
    }
}
